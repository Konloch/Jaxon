package jaxon;

import java.io.*;
import java.nio.file.Files;
import java.platform.FilePermissions;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class InstallationFiles
{
	private Change changes;
	private int serial;

	private static class Change
	{
		File file, backup;
		boolean directory, installed;
		Change next;
	}

	static void check(File file) throws IOException
	{
		for(File path = file; path != null; path = path.getParentFile())
			if(Platform.fileSystem().operations().isLink(path))
				throw new IOException("Redirected path: " + path.getPath());
	}

	private void directory(File dir) throws IOException
	{
		if(dir == null || dir.isDirectory())
			return;

		directory(dir.getParentFile());

		if(!dir.mkdir())
			throw new IOException("Could not create " + dir.getPath());

		Change entry = new Change();
		entry.file = dir;
		entry.directory = true;
		entry.next = changes;
		changes = entry;
	}

	private static boolean same(byte[] a, byte[] b)
	{
		if(a.length != b.length)
			return false;

		for(int i = 0; i < a.length; i++)
			if(a[i] != b[i])
				return false;

		return true;
	}

	void change(File file, byte[] bytes) throws IOException
	{
		change(file, bytes, -1);
	}

	void change(File file, byte[] bytes, int mode) throws IOException
	{
		check(file);

		if(file.exists() && !file.isFile())
			throw new IOException("Expected an installer file at " + file.getPath());

		FilePermissions permissions = mode < 0 ? null : Platform.permissions();

		if(file.isFile() ? bytes != null && same(bytes, Files.readAllBytes(file.toPath())) &&
				(permissions == null || permissions.mode(file) == mode) : bytes == null)
			return;

		File parent = file.getParentFile();
		directory(parent);

		String id = ".jaxon-" + Platform.process().processId() + '-' + System.currentTimeMillis() + '-' + serial++;
		File stage = new File(parent, id + ".tmp");
		Change entry = new Change();
		entry.file = file;
		boolean staged = false;

		try
		{
			if(bytes != null)
			{
				if(!(permissions == null ? stage.createNewFile() : permissions.create(stage, 0600)))
					throw new IOException("Could not stage installer file");

				staged = true;

				if(permissions != null)
					permissions.setMode(stage, 0600);

				FileOutputStream out = new FileOutputStream(stage);
				try
				{
					out.write(bytes, 0, bytes.length);
				}
				finally
				{
					out.close();
				}

				if(permissions != null)
					permissions.setMode(stage, mode);
			}

			if(file.exists())
			{
				entry.backup = new File(parent, id + ".bak");
				if(!Platform.fileSystem().operations().move(file, entry.backup, false))
					throw new IOException("Could not retire " + file.getPath());
			}

			entry.next = changes;
			changes = entry;

			if(bytes != null)
			{
				entry.installed = Platform.fileSystem().operations().move(stage, file, false);
				if(!entry.installed)
					throw new IOException("Could not install " + file.getPath());
			}
		}
		finally
		{
			if(staged && !entry.installed)
				stage.delete();
		}
	}

	void rollback(IOException e) throws IOException
	{
		boolean restored = true;
		for(Change entry = changes; entry != null; entry = entry.next)
		{
			if(entry.directory)
				entry.file.delete();
			else if(entry.installed && entry.file.exists() && !entry.file.delete())
				restored = false;

			if(entry.backup != null && !Platform.fileSystem().operations().move(entry.backup, entry.file, false))
				restored = false;
		}

		changes = null;

		if(!restored)
		{
			String message = e.getMessage();
			if(message == null)
				throw new NullPointerException("Installer rollback message is null");

			throw new IOException(message + " Installer rollback incomplete.");
		}
	}

	// Windows can keep an executing image mapped until this process exits.
	private boolean retireAfterExit(File file)
	{
		String directory = Platform.windows().systemDirectory();
		if (directory == null)
			return false;

		String command = "cmd.exe /d /v:off /q /c for /l %i in (1,1,15) do @(del /q \"%SJC_RETIRED_IMAGE%\" 2>nul & "
				+ "if not exist \"%SJC_RETIRED_IMAGE%\" exit /b 0 & \"" + directory + "\\ping.exe\" -n 2 127.0.0.1 >nul)";
		return Platform.windows().startHidden(directory + "\\cmd.exe", command, "SJC_RETIRED_IMAGE", file.getPath());
	}

	void commit(File running) throws IOException
	{
		boolean unix = Host.separator().equals("/");

		for(Change entry = changes; entry != null; entry = entry.next)
		{
			if(entry.backup == null)
				continue;

			boolean retired = entry.backup.delete() || !unix && Platform.windows().deleteOpenFile(entry.backup);
			if(!retired && !(running != null && !unix && entry.file.getPath().equals(running.getPath()) &&
					retireAfterExit(entry.backup)))
				throw new IOException("Could not remove retired file " + entry.backup.getPath());

			entry.backup = null;
		}

		changes = null;
	}
}

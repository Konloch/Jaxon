package rte;

import java.io.*;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/11/2026
 */
abstract class UnixServices implements Environment, ProcessEnvironment, FileSystem.Operations, FilePermissions
{
	private Lock locks;
	private int serial;

	private static class Lock
	{
		File file;
		long handle;
		Lock next;
	}

	abstract long lockFile(File file, boolean create) throws IOException;
	abstract boolean sameFile(long handle, File file);
	abstract long lockDirectory(File directory, int timeout) throws IOException;
	abstract void closeLock(long handle);

	public abstract String getenv(String name);

	public String lineSeparator()
	{
		return "\n";
	}

	public String userHome()
	{
		return getenv("HOME");
	}

	public String userName()
	{
		return getenv("USER");
	}

	static int spawn(NativeLibrary library, File executable, String[] arguments, long environment) throws IOException
	{
		byte[][] strings = new byte[arguments.length + 1][];
		byte[] argv = new byte[(strings.length + 1) * MAGIC.ptrSize];

		for (int i = 0; i < strings.length; i++)
		{
			String value = i == 0 ? executable.getPath() : arguments[i - 1];
			if (value.indexOf((char) 0) >= 0)
				throw new IOException("Invalid character in command line");

			byte[] text = (value + (char) 0).toByteArray();
			strings[i] = text;

			if (MAGIC.ptrSize == 8)
				MAGIC.wMem64(MAGIC.addr(argv[i * 8]), (long) MAGIC.addr(text[0]));
			else
				MAGIC.wMem32(MAGIC.addr(argv[i * 4]), (int) MAGIC.addr(text[0]));
		}

		int pid = 0;
		byte[] path = strings[0];
		int error = (int) library.function("posix_spawn").call(MAGIC.addr(pid), MAGIC.addr(path[0]), 0, 0, MAGIC.addr(argv[0]), environment);
		if (error != 0)
			throw new IOException("Could not start " + executable.getPath() + ", error " + error);

		return pid;
	}

	static int exitCode(int status)
	{
		int signal = status & 127;
		return signal == 0 ? status >> 8 & 255 : 128 + signal;
	}

	public void copy(File source, File destination, boolean replace) throws IOException
	{
		File stage = new File(destination.getParentFile(), ".copy-" + processId() + '-' + serial++);
		if (!create(stage, mode(source) & 0777))
			throw new IOException("Cannot stage copy at " + stage.getPath());

		boolean copied = false;
		try
		{
			int permissions = mode(stage);
			setMode(stage, 0600);

			InputStream input = new FileInputStream(source);
			try
			{
				Platform.fileSystem().write(stage.getPath(), 0, input, false);
			}
			finally
			{
				input.close();
			}

			setMode(stage, permissions);
			copied = move(stage, destination, replace);
			if (!copied)
				throw new IOException("Cannot copy to " + destination.getPath());
		}
		finally
		{
			if (!copied)
				stage.delete();
		}
	}

	public long lock(File file, boolean create) throws IOException
	{
		Lock entry = new Lock();

		if (!create && file.isDirectory())
			entry.handle = lockDirectory(file, 30000);
		else
		{
			entry.file = file;
			entry.handle = lockFile(file, create);
		}

		entry.next = locks;
		locks = entry;
		return entry.handle;
	}

	public void unlock(long handle)
	{
		Lock previous = null;
		for (Lock entry = locks; entry != null; entry = entry.next)
		{
			if (entry.handle == handle)
			{
				if (entry.file != null && sameFile(handle, entry.file))
					entry.file.delete();

				closeLock(handle);

				if (previous == null)
					locks = entry.next;
				else
					previous.next = entry.next;

				return;
			}

			previous = entry;
		}
	}
}

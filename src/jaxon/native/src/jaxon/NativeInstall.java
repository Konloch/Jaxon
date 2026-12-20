package jaxon;

import jaxon.project.Sha256;
import json.Json;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.platform.Platform;
import java.util.zip.ZipFile;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class NativeInstall
{
	private static final String[] SDK_FILES = {"bin/java.exe", "bin/javac.exe", "jre/lib/rt.jar", "release"};
	private File root, bin, sdk;
	private final InstallationFiles files = new InstallationFiles();

	private void sdk(boolean install) throws IOException
	{
		File owner = Host.macOS() ? sdk.getParentFile().getParentFile() : sdk;
		File marker = new File(owner, ".jaxon-sdk");
		InstallationFiles.check(marker);
		if(owner.exists() && (!marker.isFile() || !ProjectBuild.read(marker.getPath()).equals("Jaxon")))
			throw new IOException("The SDK folder belongs to another installation: " + owner.getPath());

		if(Host.separator().equals("/"))
			UnixSDK.apply(files, sdk, install);
		else
			windowsSDK(install);

		files.change(marker, install ? "Jaxon".getBytes(StandardCharsets.UTF_8) : null);
	}

	private void windowsSDK(boolean install) throws IOException
	{
		ZipFile zip = install ? new ZipFile(binimp.ByteData.jdk_zip) : null;

		try
		{
			for (String name : SDK_FILES)
			{
				byte[] bytes = install ? zip.readEntry(name) : null;

				if (install && bytes.length == 0)
					throw new IOException("Empty IDE SDK file " + name);

				files.change(new File(sdk, name), bytes);
			}
		}
		finally
		{
			if (zip != null)
				zip.close();
		}
	}

	private void apply(File profile, boolean install, String component, String token) throws IOException
	{
		boolean unix = Platform.fileSystem().separator() == '/';
		root = new File(profile, ".jaxon");
		bin = new File(root, "bin");
		sdk = new File(profile, Host.macOS() ? "Library/Java/JavaVirtualMachines/Jaxon.jdk/Contents/Home" : ".jdks/Jaxon");
		File executable = new File(bin, unix ? "jaxon" : "jaxon.exe");
		boolean all = component.equals("all");

		try
		{
			if(all)
			{
				File source = install ? Host.executable() : null;
				byte[] image = source == null ? null : new HostIO().readFile(source.getPath());
				if(install && image == null)
					throw new IOException("Cannot read the running executable");

				files.change(executable, image, unix ? 0755 : -1);
			}

			if(all || component.equals("jdk"))
				sdk(install);

			if(component.equals("api") || (all && !install))
			{
				if(install && (token == null || token.length() == 0))
					throw new IOException("Expected a nonempty API token");

				files.change(new File(root, "API.token"), install ? token.getBytes(StandardCharsets.UTF_8) : null, unix ? 0600 : -1);
			}

			if(all || component.equals("system-path"))
			{
				if(unix)
					UnixPath.update(files, profile, bin.getPath(), install);
				else
					WindowsPath.update(bin.getPath(), install);
			}
		}
		catch(IOException e)
		{
			files.rollback(e);
			throw e;
		}

		files.commit(all && !install ? executable : null);

		if(!install && (all || component.equals("jdk")))
		{
			new File(sdk, "bin").delete();
			new File(sdk, "jre/lib").delete();
			new File(sdk, "jre").delete();
			sdk.delete();

			if(Host.macOS())
			{
				sdk.getParentFile().delete();
				sdk.getParentFile().getParentFile().delete();
			}
		}

		if(all && !install)
			bin.delete();
	}

	private static File installedExecutable(String name, boolean windows) throws IOException
	{
		String path = Host.environment("PATH");
		if (path != null)
		{
			char separator = windows ? ';' : ':';
			boolean quoted = false;
			int start = 0;
			for (int i = 0; i <= path.length(); i++)
			{
				if (windows && i < path.length() && path.charAt(i) == '"')
					quoted = !quoted;

				if (i < path.length() && (path.charAt(i) != separator || quoted))
					continue;

				String directory = path.substring(start, i);
				start = i + 1;

				if (windows && directory.length() >= 2 && directory.startsWith("\"") && directory.endsWith("\""))
					directory = directory.substring(1, directory.length() - 1);

				if (directory.length() == 0 && windows)
					continue;

				File file = new File(directory.length() == 0 ? "." : directory, name);
				if (file.isFile() && (windows || Platform.fileSystem().operations().canExecute(file)))
					return file.toPath().toRealPath().toFile();
			}
		}

		throw new IOException("Cannot find an installed " + name + " on PATH");
	}

	private static boolean download(File copy) throws IOException
	{
		PackageDownload.download("https://api.github.com/repos/Konloch/Jaxon/releases/latest", copy, 4 << 20);
		Json release = Json.parse(ProjectBuild.read(copy.getPath()));
		String tag = release.get("tag_name").stringValue();
		String version = tag.startsWith("v") ? tag.substring(1) : tag;
		SourceCatalog.checkVersion(version);
		String current = Host.version();

		if (!SourceCatalog.newer(version, current))
		{
			System.out.println("Jaxon " + current + " is up to date. Latest release is " + version + ".");
			return false;
		}

		System.out.println("Jaxon " + current + " is outdated. Upgrading to " + version + ".");
		String name = "jaxon-" + version + "-" + Host.target() + (Host.separator().equals("\\") ? ".exe" : "");
		for (Json asset : release.get("assets"))
		{
			if (!name.equals(asset.get("name").stringValue()))
				continue;

			Json digest = asset.get("digest");
			if (digest == null || digest.type() != Json.STRING)
				throw new IOException("Missing SHA-256 for " + name);

			String url = "https://github.com/Konloch/Jaxon/releases/download/" + tag + "/" + name;
			int size = PackageDownload.download(url, copy, 128 << 20);
			if (size == 0 || !String.valueOf(size).equals(asset.get("size").numberText()))
				throw new IOException("Incomplete download of " + name);

			byte[] data = new HostIO().readFile(copy.getPath());
			if (data == null || data.length != size)
				throw new IOException("Cannot read " + name);

			Sha256 hash = new Sha256();
			hash.update(data, 0, data.length);
			String expected = digest.stringValue();
			if (!expected.equals("sha256:" + SourceRepository.hex(hash.digest())))
				throw new IOException("SHA-256 mismatch for " + name);

			return true;
		}

		throw new IOException("Missing release asset " + name);
	}

	private static int upgrade(boolean remote) throws IOException
	{
		File source = Platform.process().executable();
		if (source == null || !source.isFile())
			throw new IOException("Cannot find the Jaxon executable to upgrade from");

		boolean windows = Platform.fileSystem().separator() == '\\';
		String name = windows ? "jaxon.exe" : "jaxon";
		File installed = installedExecutable(name, windows);
		boolean running = source.toPath().toRealPath().toString().equals(installed.getPath());

		if (!remote && running)
		{
			System.out.println("Already running " + installed.getPath());
			return 0;
		}

		File stage = new File(installed.getParentFile(), ".jaxon-upgrade-" + Host.processId());
		if (!stage.mkdir())
			throw new IOException("Cannot stage the upgrade in " + stage.getPath());

		File copy = new File(stage, name);

		try
		{
			if (remote)
			{
				if (!download(copy))
					return 0;
			}
			else
				Files.copy(source.toPath(), copy.toPath());

			Host.makeExecutable(copy);

			if (windows && running)
			{
				// Windows keeps the running executable locked until this process exits.
				File previous = new File(installed.getParentFile(), ".jaxon-previous.exe");
				Host.checkPath(previous);

				if (!Host.replace(installed, previous))
					throw new IOException("Cannot move " + installed.getPath());

				if (!Host.move(copy, installed, false))
				{
					if (!Host.move(previous, installed, false))
						throw new IOException("Restore Jaxon from " + previous.getPath());

					throw new IOException("Cannot replace " + installed.getPath());
				}
			}
			else if (!Host.replace(copy, installed))
				throw new IOException("Cannot replace " + installed.getPath() + ". Check write access and close other running copies.");
		}
		finally
		{
			if (copy.exists())
				copy.delete();

			stage.delete();
		}

		System.out.println("Upgraded " + installed.getPath());
		return 0;
	}

	static int run(String action, String component, String token) throws IOException
	{
		boolean upgrade = action.equals("upgrade"), unix = Platform.fileSystem().separator() == '/';
		File profile = null;

		if(unix || !upgrade)
		{
			String home = Host.home();
			if(home == null)
			{
				if(upgrade)
					return upgrade(component.equals("remote"));

				throw new IOException(unix ? "Missing HOME" : "Missing USERPROFILE");
			}

			profile = Host.absoluteFile(home);

			if(unix)
			{
				profile = profile.toPath().toRealPath().toFile();
				if(!profile.isDirectory())
					throw new IOException("Expected HOME to be a directory");
			}
		}

		long lock = unix ? Platform.fileSystem().operations().lock(profile, false) : Platform.windows().acquireMutex("JaxonInstaller", 30000);

		try
		{
			if(upgrade)
				return upgrade(component.equals("remote"));

			new NativeInstall().apply(profile, action.equals("install"), component, token);
		}
		finally
		{
			if(unix)
				Platform.fileSystem().operations().unlock(lock);
			else
				Platform.windows().releaseMutex(lock);
		}

		System.out.println("Jaxon " + action + ' ' + component + " complete.");
		return 0;
	}
}

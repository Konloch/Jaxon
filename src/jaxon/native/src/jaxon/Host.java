package jaxon;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.platform.FilePermissions;
import java.platform.Platform;
import yaml.Yaml;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Host
{
	static String version()
	{
		String version = Platform.getBuild().getVersion();

		if (version.length() > 0)
			return version;

		// Compilers that predate BuildInfo can still embed Jaxon's own manifest.
		String manifest = MAGIC.getNamedString("jaxon.yaml");
		Yaml field = manifest == null ? null : Yaml.parse(manifest).get("version");
		return field == null ? "bootstrap" : field.stringValue();
	}

	static String versionHash()
	{
		return Platform.getBuild().getVersionHash();
	}

	static String separator()
	{
		return Platform.fileSystem().separator() == '/' ? "/" : "\\";
	}

	static boolean macOS()
	{
		return Platform.environment().platform().equals("macOS");
	}

	static String home()
	{
		return environment(Platform.fileSystem().separator() == '/' ? "HOME" : "USERPROFILE");
	}

	static String environment(String name)
	{
		return System.getenv(name);
	}

	static File executable()
	{
		return Platform.process().executable();
	}

	static int processId()
	{
		return Platform.process().processId();
	}

	static String target()
	{
		return Jaxon.lower(Platform.environment().platform()) + "-" + Platform.environment().architecture();
	}

	static int run(File executable, String[] arguments) throws IOException
	{
		return Platform.process().run(executable, arguments);
	}

	static void printChar(char c)
	{
		System.out.printChar(c);
	}

	static void makeExecutable(File file) throws IOException
	{
		if (Platform.fileSystem().separator() == '/')
		{
			FilePermissions permissions = Platform.permissions();
			int mode = permissions.mode(file);
			permissions.setMode(file, mode | (mode & 0444) >> 2 | 0100);
		}
	}

	static File absoluteFile(String value) throws IOException
	{
		File file = new File(value);
		if (!file.isAbsolute())
			throw new IOException("Expected an absolute locked file URI");

		return file;
	}

	static String readLine() throws IOException
	{
		ByteArrayOutputStream line = new ByteArrayOutputStream();
		int c;
		while ((c = System.in.read()) >= 0 && c != 10)
		{
			if (line.size() >= 4095)
				throw new IOException("Target selection is too long");

			line.write(c);
		}

		return HostIO.decodeUTF8(line.toByteArray());
	}

	static void checkPath(File file) throws IOException
	{
		if (Platform.fileSystem().operations().isLink(file))
			throw new IOException("Redirected path: " + file.getPath());
	}

	static FileChannel lockProject() throws IOException
	{
		return lockProject(null);
	}

	static FileChannel lockProject(File root) throws IOException
	{
		Path path = new File(root, "build.lock").toPath();
		return FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE);
	}

	static void removeLegacyLock(File file) throws IOException
	{
		FileChannel.open(file.toPath(), StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE).close();
	}

	static boolean replace(File source, File dest)
	{
		return move(source, dest, true);
	}

	static boolean move(File source, File dest, boolean replace)
	{
		try
		{
			if (replace)
				Files.move(source.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			else
				Files.move(source.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE);

			return true;
		}
		catch (IOException e)
		{
			return false;
		}
	}

	static int install(String action, String component, String token) throws IOException
	{
		return NativeInstall.run(action, component, token);
	}
}

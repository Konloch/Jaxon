package jaxon;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.net.URISyntaxException;
import java.nio.channels.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import yaml.Yaml;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Host
{
	private static final HashMap<Path, ProjectLock> locks = new HashMap<>();

	static String version()
	{
		File build = executable().getParentFile();

		if (build == null || !build.getName().equals("build"))
			return "bootstrap";

		File manifest = new File(build.getParentFile(), "jaxon.yaml");

		try
		{
			Yaml version = ProjectBuild.manifest(ProjectBuild.read(manifest.getPath())).get("version");
			return version == null ? "" : version.stringValue();
		}
		catch (IOException e)
		{
			return "bootstrap";
		}
	}

	static String versionHash()
	{
		return "";
	}

	static String separator()
	{
		return File.separator;
	}

	static String home()
	{
		return System.getProperty("user.home");
	}

	static void printChar(char c)
	{
		System.out.print(c);
	}

	static File executable()
	{
		try
		{
			return Paths.get(Jaxon.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toFile();
		}
		catch (URISyntaxException e)
		{
			throw new IllegalStateException("Could not locate the Jaxon classes", e);
		}
	}

	static String environment(String name)
	{
		if (name.equals("USERPROFILE"))
			return System.getProperty("user.home");

		String value = System.getProperty(name.toLowerCase(java.util.Locale.ROOT).replace('_', '.'));
		return value == null ? System.getenv(name) : value;
	}

	static int processId()
	{
		String name = ManagementFactory.getRuntimeMXBean().getName();
		int end = name.indexOf('@');
		return Integer.parseInt(end < 0 ? name : name.substring(0, end));
	}

	static File absoluteFile(String path) throws IOException
	{
		if (File.separatorChar == '\\' && path.startsWith("///"))
			path = path.substring(3);

		File file = new File(path);
		if (!file.isAbsolute())
			throw new IOException("Expected an absolute locked file URI");

		return file;
	}

	static String readLine() throws IOException
	{
		BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
		String value = input.readLine();
		return value == null ? "" : value;
	}

	static void checkPath(File file) throws IOException
	{
		Path path = file.toPath();
		try
		{
			BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			if (attributes.isSymbolicLink() || attributes.isOther() || !path.toRealPath().equals(path.toRealPath(LinkOption.NOFOLLOW_LINKS)))
				throw new IOException("Redirected path: " + file);
		}
		catch (NoSuchFileException ignored) {}
	}

	static Closeable lockProject() throws IOException
	{
		return lockProject(null);
	}

	static synchronized Closeable lockProject(File root) throws IOException
	{
		Path dir = (root == null ? new File(".") : root).toPath().toRealPath();
		Path path = dir.resolve("build.lock");

		for (ProjectLock active : locks.values())
			if (active.path.equals(path))
				throw new IOException("Cannot lock " + path);

		try
		{
			ProjectLock lock = new ProjectLock(path);
			locks.put(path, lock);
			return lock;
		}
		catch (IOException | OverlappingFileLockException e)
		{
			throw new IOException("Cannot lock " + path + ". Check write access and other running Jaxon commands.", e);
		}
	}

	private static class ProjectLock implements Closeable
	{
		final Path path;
		final FileChannel channel;

		static
		{
			if (File.separatorChar == '/')
				Runtime.getRuntime().addShutdownHook(new Thread(() ->
				{
					synchronized (Host.class)
					{
						for (ProjectLock active : locks.values().toArray(new ProjectLock[0]))
							try { active.close(); }
							catch (IOException ignored) {}

						locks.clear();
					}
				}));
		}

		ProjectLock(Path path) throws IOException
		{
			this.path = path;

			if (File.separatorChar == '\\')
			{
				channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.DELETE_ON_CLOSE);
				return;
			}

			// Unix unlinks DELETE_ON_CLOSE files immediately. Keep the name visible until release.
			boolean created = true;
			try { Files.createFile(path); }
			catch (FileAlreadyExistsException existing) { created = false; }

			BasicFileAttributes before = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			if (!before.isRegularFile() || before.size() != 0)
				throw new IOException("Unexpected build lock at " + path);

			if (before.fileKey() == null && !created)
				throw new IOException("Cannot verify the existing build lock at " + path);

			channel = FileChannel.open(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
			try
			{
				if (channel.tryLock() == null)
					throw new IOException("Another Jaxon command holds " + path);

				// A previous owner may have unlinked the inode between our open and tryLock.
				Object key = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).fileKey();
				if (key == null ? before.fileKey() != null : !key.equals(before.fileKey()))
					throw new IOException("The build lock changed at " + path);
			}
			catch (IOException | RuntimeException e)
			{
				channel.close();
				throw e;
			}
		}

		public void close() throws IOException
		{
			synchronized (Host.class)
			{
				if (locks.get(path) != this)
					return;

				try
				{
					if (File.separatorChar != '\\')
						Files.delete(path);
				}
				finally
				{
					locks.remove(path);
					channel.close();
				}
			}
		}
	}

	static void removeLegacyLock(File file) throws IOException
	{
		Path path = file.toPath();
		try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS))
		{
			if (channel.tryLock() == null)
				throw new IOException("Another Jaxon command holds " + path);

			if (channel.size() == 0)
				Files.delete(path);
		}
	}

	static void makeExecutable(File file) throws IOException
	{
		if (File.separatorChar == '/' && !file.setExecutable(true, false))
			throw new IOException("Could not set executable permission on " + file);
	}

	static boolean replace(File source, File destination)
	{
		if (move(source, destination, true))
			return true;

		if (File.separatorChar != '\\' || !destination.isFile() || !source.isFile())
			return false;

		// Windows can briefly keep a just-exited executable open.
		for (int attempt = 0; attempt < 10; attempt++)
		{
			try
			{
				Thread.sleep(100);
			}
			catch (InterruptedException e)
			{
				Thread.currentThread().interrupt();
				return false;
			}

			if (move(source, destination, true))
				return true;
		}

		return false;
	}

	static boolean move(File source, File destination, boolean replace)
	{
		try
		{
			if (!replace)
				Files.move(source.toPath(), destination.toPath());
			else
			{
				try
				{
					Files.move(source.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				}
				catch (AtomicMoveNotSupportedException e)
				{
					Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			}

			return true;
		}
		catch (IOException e)
		{
			return false;
		}
	}

	static String target() throws IOException
	{
		String os = System.getProperty("os.name"), arch = System.getProperty("os.arch");

		if (File.separatorChar == '\\')
			os = "windows";
		else if (os.equals("Mac OS X"))
			os = "macos";
		else if (!os.equals("Linux") && !os.equals("FreeBSD"))
			throw new IOException("Unsupported Jaxon platform: " + os);

		if (arch.equals("i386") || arch.equals("i486") || arch.equals("i586") || arch.equals("i686"))
			arch = "x86";

		String target = ProjectBuild.targetName(os + "-" + arch);
		if (target == null)
			throw new IOException("Unsupported Jaxon architecture for " + os + ": " + arch);

		return target;
	}

	static int run(File executable, String[] arguments) throws IOException
	{
		ProcessBuilder command = new ProcessBuilder(executable.getAbsolutePath());
		for (String argument : arguments)
			command.command().add(argument);

		try
		{
			return command.inheritIO().start().waitFor();
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while running " + executable, e);
		}
	}

	private static File nativeExecutable() throws IOException
	{
		String path = System.getProperty("jaxon.native");
		String target = File.separatorChar == '\\' ? "windows-x86" : target();
		File dir = path == null ? new File(executable().getParentFile(), "../../../build/" + target) : new File(path);
		return new File(dir, File.separatorChar == '\\' ? "jaxon.exe" : "jaxon");
	}

	static int install(String action, String component, String token) throws IOException
	{
		File executable = nativeExecutable();
		if (action.equals("upgrade") && !executable.isFile())
			throw new IOException("Cannot find the Jaxon executable to upgrade from");

		ProcessBuilder command = new ProcessBuilder(executable.getPath(), action, component);
		String path = System.getProperty("path");
		if (action.equals("upgrade") && path != null)
			command.environment().put("PATH", path);

		if (component.equals("all"))
			command.command().remove(2);
		else if (token != null)
			command.command().add(token);

		try
		{
			return command.inheritIO().start().waitFor();
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IOException("Installation interrupted", e);
		}
	}
}

package java.platform;

import java.awt.Theme;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Platform
{
	private static BuildInfo build;
	private static Console console;
	private static FileSystem fileSystem;
	private static Network network;
	private static Clock clock;
	private static Http http;
	private static NativeLibraries libraries;
	private static ProcessEnvironment process;
	private static Environment environment;
	private static FilePermissions permissions;
	private static WindowsServices windows;
	private static Theme theme;

	public static Theme getTheme()
	{
		if (theme == null)
			theme = new Theme();

		return theme;
	}

	public static BuildInfo getBuild()
	{
		if (build == null)
			build = new BuildInfo();

		return build;
	}

	public static NativeLibraries libraries()
	{
		if (libraries == null)
			throw new RuntimeException("No native library provider available");

		return libraries;
	}

	public static Registration libraries(NativeLibraries service)
	{
		return new Registration().libraries(service);
	}

	public static Http http()
	{
		if (http == null)
			throw new RuntimeException("No http provider available");

		return http;
	}

	public static Registration http(Http service)
	{
		return new Registration().http(service);
	}

	public static ProcessEnvironment process()
	{
		if (process == null)
			throw new RuntimeException("No process provider available");

		return process;
	}

	public static Registration process(ProcessEnvironment service)
	{
		return new Registration().process(service);
	}

	public static Environment environment()
	{
		if (environment == null)
			environment = SystemBackend.environment();

		return environment;
	}

	public static Registration environment(Environment service)
	{
		return new Registration().environment(service);
	}

	public static FilePermissions permissions()
	{
		if (permissions == null)
			throw new RuntimeException("No file permissions provider available");

		return permissions;
	}

	public static Registration permissions(FilePermissions service)
	{
		return new Registration().permissions(service);
	}

	public static WindowsServices windows()
	{
		if (windows == null)
			throw new RuntimeException("No windows provider available");

		return windows;
	}

	public static Registration windows(WindowsServices service)
	{
		return new Registration().windows(service);
	}

	public static boolean hasConsole()
	{
		if (console == null)
			console = SystemBackend.console();

		return console != null;
	}

	public static Console console()
	{
		if (!hasConsole())
			throw new UnsupportedOperationException("No console available");

		return console;
	}

	public static FileSystem fileSystem()
	{
		if (fileSystem == null)
			throw new UnsupportedOperationException("No file system available");

		return fileSystem;
	}

	public static char separator()
	{
		return fileSystem == null ? SystemBackend.separator() : fileSystem.separator();
	}

	public static String pathKey(String path)
	{
		return fileSystem instanceof FileSystem.PathKeys ? ((FileSystem.PathKeys) fileSystem).pathKey(path) : path;
	}

	public static Network network()
	{
		if (network == null)
			throw new UnsupportedOperationException("No network available");

		return network;
	}

	public static Clock clock()
	{
		if (clock == null)
			clock = SystemBackend.clock();

		return clock;
	}

	public static void exit(int status)
	{
		SystemBackend.exit(status);
	}

	public static Registration console(Console service)
	{
		return new Registration().console(service);
	}

	public static Registration fileSystem(FileSystem service)
	{
		return new Registration().fileSystem(service);
	}

	public static Registration network(Network service)
	{
		return new Registration().network(service);
	}

	public static Registration clock(Clock service)
	{
		return new Registration().clock(service);
	}

	public static class Registration
	{
		private Console console;
		private FileSystem fileSystem;
		private Network network;
		private Clock clock;
		private Http http;
		private NativeLibraries libraries;
		private ProcessEnvironment process;
		private Environment environment;
		private FilePermissions permissions;
		private WindowsServices windows;

		public Registration libraries(NativeLibraries service)
		{
			libraries = service;
			return this;
		}

		public Registration http(Http service)
		{
			http = service;
			return this;
		}

		public Registration process(ProcessEnvironment service)
		{
			process = service;
			return this;
		}

		public Registration environment(Environment service)
		{
			environment = service;
			return this;
		}

		public Registration permissions(FilePermissions service)
		{
			permissions = service;
			return this;
		}

		public Registration windows(WindowsServices service)
		{
			windows = service;
			return this;
		}

		public Registration console(Console service)
		{
			console = service;
			return this;
		}

		public Registration fileSystem(FileSystem service)
		{
			fileSystem = service;
			return this;
		}

		public Registration network(Network service)
		{
			network = service;
			return this;
		}

		public Registration clock(Clock service)
		{
			clock = service;
			return this;
		}

		public void define()
		{
			if (libraries != null)
				Platform.libraries = libraries;

			if (http != null)
				Platform.http = http;

			if (process != null)
				Platform.process = process;

			if (environment != null)
				Platform.environment = environment;

			if (permissions != null)
				Platform.permissions = permissions;

			if (windows != null)
				Platform.windows = windows;

			if(console != null)
				Platform.console = console;

			if(fileSystem != null)
				Platform.fileSystem = fileSystem;

			if(network != null)
				Platform.network = network;

			if(clock != null)
				Platform.clock = clock;
		}
	}
}

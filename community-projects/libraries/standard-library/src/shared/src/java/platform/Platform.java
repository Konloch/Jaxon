package java.platform;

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
	private static FileOperations files;
	private static FilePermissions permissions;
	private static Installation installation;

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

	public static FileOperations files()
	{
		if (files == null)
			throw new RuntimeException("No files provider available");

		return files;
	}

	public static Registration files(FileOperations service)
	{
		return new Registration().files(service);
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

	public static Installation installation()
	{
		if (installation == null)
			throw new RuntimeException("No installation provider available");

		return installation;
	}

	public static Registration installation(Installation service)
	{
		return new Registration().installation(service);
	}

	public static Console console()
	{
		if(console != null)
			return console;

		if(System._system != null)
			return System._system;

		throw new RuntimeException("No console available");
	}

	public static FileSystem fileSystem()
	{
		if(fileSystem != null)
			return fileSystem;

		if(System._system != null)
			return System._system;

		throw new RuntimeException("No file system available");
	}

	public static Network network()
	{
		if(network != null)
			return network;

		if(System._system != null && System._system.network != null)
			return System._system.network;

		throw new RuntimeException("No network available");
	}

	public static Clock clock()
	{
		if(clock != null)
			return clock;

		throw new RuntimeException("No clock available");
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
		private FileOperations files;
		private FilePermissions permissions;
		private Installation installation;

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

		public Registration files(FileOperations service)
		{
			files = service;
			return this;
		}

		public Registration permissions(FilePermissions service)
		{
			permissions = service;
			return this;
		}

		public Registration installation(Installation service)
		{
			installation = service;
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

			if (files != null)
				Platform.files = files;

			if (permissions != null)
				Platform.permissions = permissions;

			if (installation != null)
				Platform.installation = installation;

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

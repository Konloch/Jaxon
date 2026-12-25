package jaxon;

import jaxon.cli.Help;
import sjc.compbase.Context;

import java.io.File;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Jaxon
{
	private static final String USAGE = "Run jaxon help for commands and examples.";

	public static void main(String[] args)
	{
		if(args.length > 0)
			args[0] = lower(args[0]);

		if(args.length > 1 && args[0].equals("build") && !args[1].endsWith(".java"))
			args[1] = lower(args[1]);

		System.exit(run(args));
	}

	static String lower(String value)
	{
		char[] text = new char[value.length()];
		for(int i = 0; i < text.length; i++)
		{
			char c = value.charAt(i);
			text[i] = c >= 'A' && c <= 'Z' ? (char) (c + 32) : c;
		}

		return new String(text);
	}

	public static int run(String[] args)
	{
		if(args.length == 0 || args[0].equals("help") || args[0].equals("--help"))
		{
			Help.print(Host.version());
			return 0;
		}

		if (args[0].equals("key"))
			return AndroidSigning.run(args);

		if(args[0].equals("new") || args[0].equals("add") || args[0].equals("remove") || args[0].equals("outdated"))
			return Deploy.run(args);

		if(args[0].equals("search") || args[0].equals("info") || args[0].equals("publish"))
			return Packages.run(args);

		if(args[0].equals("install") || args[0].equals("uninstall") || args[0].equals("upgrade"))
			return Installer.run(args);

		if (args[0].equals("toolchain"))
			return DevkitARM.toolchain(args);

		if (args[0].equals("build"))
		{
			boolean analyze = false, release = false;
			for (int i = args.length - 1; i > 0; i--)
			{
				if (args[i].equals("--release"))
				{
					if (release)
						return error("Duplicate --release option");

					release = true;
				}
				else if (args[i].equals("--analyze"))
				{
					if (analyze)
						return error("Duplicate --analyze option");

					analyze = true;
				}
				else
					continue;

				String[] options = new String[args.length - 1];
				for (int j = 0; j < options.length; j++)
					options[j] = args[j < i ? j : j + 1];

				args = options;
			}

			if (release && (args.length > 2 || args.length == 2 && args[1].endsWith(".java")))
				return error("Usage: jaxon build android-arm64 --release");

			if (args.length > 1 && args[1].endsWith(".java"))
			{
				if (args.length == 2)
					return ProjectBuild.single(args[1], null, null, analyze);

				if (args.length == 4 && args[2].equals("--target"))
					return ProjectBuild.single(args[1], args[3], null, analyze);

				return error("Usage: jaxon build <file.java> [--target <target>] [--analyze]");
			}

			if (args.length <= 2)
				return ProjectBuild.run(args.length == 2 ? args[1] : null, null, analyze, release);

			return Build.run(args, analyze);
		}

		if (args[0].equals("run"))
		{
			boolean project = new File("jaxon.yaml").isFile();
			if (!project && (args.length < 2 || !args[1].endsWith(".java")))
				return error("Missing jaxon.yaml. Usage: jaxon run <file.java> [arguments...]");

			int start = project ? 1 : 2;
			String[] arguments = new String[args.length - start];
			for (int i = 0; i < arguments.length; i++)
				arguments[i] = args[i + start];

			if (!project)
				return ProjectBuild.single(args[1], null, arguments, false);

			return ProjectBuild.run(null, arguments, false, false);
		}

		String command = args[0];
		boolean version = command.equals("version") || command.equals("-v") || command.equals("-version") || command.equals("--version");

		if(args.length == 1 && version)
		{
			String hash = Host.versionHash();
			System.out.println("Jaxon Version: " + Host.version() + (hash.length() == 0 ? "" : " (" + hash.substring(0, 6) + ")"));
			return 0;
		}

		if(args.length > 1 && args[0].equals("sjc"))
		{
			String[] options = new String[args.length - 1];
			for(int i = 0; i < options.length; i++)
				options[i] = args[i + 1];

			return compile(options);
		}

		if(command.equals("package"))
			return error("Use jaxon new <name> [targets and libraries] to create a project. Run jaxon build to compile it.");

		if(version || command.equals("sjc"))
			System.out.println("Incorrect arguments for jaxon " + command);
		else
			System.out.println("Unknown command: " + command);

		System.out.println(USAGE);
		return 1;
	}

	static int error(String message)
	{
		System.out.println(message);
		return 1;
	}

	public static int compile(String[] options)
	{
		return compile(options, new HostIO(), true);
	}

	public static int compile(String[] options, HostIO host, boolean symbols)
	{
		Context ctx = new DesktopContext(host);
		int result = ctx.compile(options, "Jaxon");

		if (result == 0 && host.analysis != null)
			host.analysis.measure(ctx, host);

		if(result == 0 && symbols)
			ctx.writeSymInfo();

		return host.failed ? 1 : result;
	}
}

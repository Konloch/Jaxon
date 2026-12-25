package jaxon;

import java.io.File;
import java.io.IOException;
import sjc.compbase.Context;
import sjc.output.AMD64Object;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class Console64 extends ConsoleSDK
{
	private final String target;
	private final boolean windows;
	private File root, python, runtime;

	Console64(String target)
	{
		this.target = target;
		windows = !target.equals("ps4");
	}

	static boolean supports(String target)
	{
		return target.equals("ps4") || target.equals("xboxone") || target.equals("xboxseries");
	}

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		this.root = root;
		runtime = new File(root, "build/jaxon");

		if (!suffix.equals(".exe"))
			throw new IOException("The " + target + " packaging tools require Windows");

		if (windows)
		{
			require(root, "bin/10.0.26100.0/x64/makeappx.exe");
			require(root, "bin/10.0.26100.0/x64/signtool.exe");
			require(root, "Include/10.0.26100.0/cppwinrt/winrt/base.h");
		}
		else
		{
			require(root, "bin/windows/create-fself.exe");
			require(root, "bin/windows/create-gp4.exe");
			require(root, "bin/windows/PkgTool.Core.exe");
			require(root, "lib/crt1.o");
			require(root, "link.x");
		}

		String path = Host.environment("PATH");
		int start = 0;
		while (path != null && start < path.length())
		{
			int end = path.indexOf(';', start);
			if (end < 0)
				end = path.length();

			File folder = new File(path.substring(start, end));
			python = new File(folder, "python" + suffix);
			if (folder.isAbsolute() && python.isFile())
				return;

			start = end + 1;
		}

		throw new IOException("Missing Python 3 on PATH");
	}

	int prepare(File project) throws IOException
	{
		File script = new File("community-projects/libraries/stdlib/src/console64/build.py");
		return Host.run(python, new String[]{script.getPath(), "prepare", target, root.getPath(), project.getPath()});
	}

	void ready() throws IOException
	{
		if (!new File(runtime, "runtime.o").isFile())
			throw new IOException("Run jaxon toolchain prepare " + target + " <Jaxon3D> from the Jaxon repository");

		require(runtime, "build.py");
		require(runtime, "Screen.java");
		require(runtime, "GameBuffer.java");
		require(runtime, "ConsoleClock.java");
		require(runtime, "ThrowFrame.java");
		require(runtime, "awt/AwtRenderer.java");
		require(runtime, "awt/DrawBackend.java");
	}

	int build(HostIO host, SourcePaths inputs, File output, boolean analyze, String version, String[] libraries) throws IOException
	{
		ready();
		inputs.add(new File(runtime, "Screen.java").getPath());
		inputs.add(new File(runtime, "GameBuffer.java").getPath());
		inputs.add(new File(runtime, "ConsoleClock.java").getPath());
		inputs.add(new File(runtime, "ThrowFrame.java").getPath());

		if (!ProjectBuild.forceSoftware())
			host.sdkRoot = new File(runtime, "awt").getPath() + Host.separator();

		File binary = new File(output.getPath() + ".bin");
		AMD64Object image = new AMD64Object(windows, 4096 * 1024);
		Context compiler = new DesktopContext(host);
		compiler.imgOut = image;

		String[] flags = {"-t", "amd64", "-s", "4096k", "-a", String.valueOf(AMD64Object.BASE), "-l", "-b", "-O", binary.getName()};
		String[] options = new String[flags.length + inputs.size()];
		int index = 0;
		for (String flag : flags)
			options[index++] = flag;

		for (String input : inputs.array())
			options[index++] = input;

		int status = compiler.compile(options, target);
		if (status != 0 || host.failed)
			return 1;

		if (analyze)
		{
			BinaryAnalysis analysis = new BinaryAnalysis();
			analysis.measure(compiler, host);
			analysis.print((int) binary.length());
		}

		DeployFiles.write(new File(output.getPath() + ".s"), image.assembly(binary.getName()));
		return link(output, new File(output.getPath() + ".o"), new File(output.getPath() + ".elf"), version, libraries);
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		String[] args = {require(runtime, "build.py").getPath(), "link", target, root.getPath(), output.getPath(),
				version == null ? "1.0.0" : version, object.getPath()};
		return runLink(python, args, object, libraries);
	}
}

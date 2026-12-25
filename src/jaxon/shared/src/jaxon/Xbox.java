package jaxon;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import sjc.compbase.Context;
import sjc.output.XboxImage;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class Xbox extends ConsoleSDK
{
	private File clang, linker, cxbe, lib, startup, map;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		File llvm = new File(tools.getParentFile(), "llvm/bin");
		clang = require(llvm, "clang" + suffix);
		linker = require(llvm, "ld.lld" + suffix);
		cxbe = require(root, "tools/cxbe/cxbe" + suffix);
		lib = new File(root, "lib");
		require(lib, "nxdk.lib");
		require(lib, "nxdk_usb.lib");
		require(lib, "xboxkrnl.lib");
		require(lib, "hal/video.h");
		require(lib, "usb/libusbohci_xbox/xid_driver.h");
	}

	int build(HostIO host, SourcePaths inputs, File output, boolean analyze, String version, String[] libraries) throws IOException
	{
		String path = output.getPath();
		File source = new File(path + ".c");
		File assembly = new File(path + ".s");
		File binary = new File(path + ".bin");
		File object = new File(path + ".obj");
		File exe = new File(path + ".exe");
		startup = new File(path + ".start.obj");
		map = new File(path + ".map");

		DeployFiles.write(source, WebRuntime.text("xbox/start.c"));
		int status = Host.run(clang, new String[]{"--no-default-config", "-target", "i386-pc-win32", "-march=pentium3",
				"-ffreestanding", "-nostdlib", "-fno-builtin", "-O2", "-DNXDK", "-DXBOX=1", "-Wno-builtin-macro-redefined",
				"-D__STDC__=1", "-U__STDC_NO_THREADS__", "-isystem", lib + "/pdclib/include", "-I", lib.getPath(),
				"-I", lib + "/xboxrt/libc_extensions", "-I", lib + "/pdclib/platform/xbox/include", "-I", lib + "/winapi",
				"-I", lib + "/winapi/winmm", "-I", lib + "/xboxrt/vcruntime", "-I", lib + "/xboxrt",
				"-I", lib + "/usb/libusbohci/inc", "-I", lib + "/usb/libusbohci_xbox", "-c", source.getPath(), "-o", startup.getPath()});
		if (status != 0)
			return status;

		// SJC emits absolute IA-32 addresses. Resolve the image location before the final compile.
		int base = 0x100000;
		for (int pass = 0; pass < 2; pass++)
		{
			XboxImage image = new XboxImage(base);
			Context compiler = new DesktopContext(host);
			compiler.imgOut = image;
			compiler.writableCode = true;

			String[] flags = {"-t", "ia32", "-s", "4096k", "-a", String.valueOf(base), "-l", "-b", "-O", binary.getName()};
			String[] options = new String[flags.length + inputs.size()];
			int index = 0;
			for (String flag : flags)
				options[index++] = flag;

			for (String input : inputs.array())
				options[index++] = input;

			status = compiler.compile(options, "xbox");
			if (status != 0 || host.failed)
				return 1;

			DeployFiles.write(assembly, image.assembly(binary.getPath().replace('\\', '/')));
			status = Host.run(clang, new String[]{"--no-default-config", "-target", "i386-pc-win32", "-c", assembly.getPath(), "-o", object.getPath()});
			if (status != 0)
				return status;

			status = link(output, object, exe, version, libraries);
			if (status != 0)
				return status;

			int address = address();
			if (address == base)
			{
				if (analyze)
				{
					BinaryAnalysis analysis = new BinaryAnalysis();
					analysis.measure(compiler, host);
					analysis.print((int) binary.length());
				}

				return Host.run(cxbe, new String[]{"-OUT:" + path, "-TITLE:" + host.mainClass, exe.getPath()});
			}

			base = address;
		}

		throw new IOException("Xbox Java image moved during the final link");
	}

	private int address() throws IOException
	{
		String text = HostIO.decodeUTF8(Files.readAllBytes(map.toPath()));
		int start = text.indexOf(" _image ");
		if (start < 0)
			throw new IOException("Missing Xbox Java image in " + map);

		start += 8;
		while (start < text.length() && text.charAt(start) == ' ')
			start++;

		int end = text.indexOf(' ', start);
		if (end <= start)
			throw new IOException("Invalid Xbox Java image address in " + map);

		return Integer.parseInt(text.substring(start, end), 16);
	}

	@Override
	int link(File output, File object, File exe, String version, String[] libraries) throws IOException
	{
		String[] args = {"-flavor", "link", "-machine:X86", "-subsystem:windows", "-fixed", "-base:0x10000",
				"-stack:1048576", "-out:" + exe, "-map:" + map, startup.getPath(), object.getPath(),
				lib + "/nxdk_usb.lib", lib + "/nxdk.lib", lib + "/xboxkrnl.lib"};
		return runLink(linker, args, object, libraries);
	}
}

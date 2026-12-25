package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class PS2 extends ConsoleSDK
{
	private File gcc, script, library;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "ee/bin/mips64r5900el-ps2-elf-gcc" + suffix);
		require(tools, "ee/mips64r5900el-ps2-elf/lib/crt0.o");
		require(tools, "ee/mips64r5900el-ps2-elf/lib/libc.a");

		script = require(root, "ps2sdk/ee/startup/linkfile");
		library = new File(root, "ps2sdk/ee/lib");
		require(library, "libdraw.a");
		require(library, "libgraph.a");
		require(library, "libdma.a");
		require(library, "libpad.a");
		require(library, "libkernel.a");
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		// Link the native code in PS2SDK's fat objects without invoking the GCC LTO compiler.
		String[] args = {"-T", script.getPath(), "-G0", "-fno-lto", "-Wl,-zmax-page-size=128", "-L" + library.getPath(),
				object.getPath(), "-ldraw", "-lgraph", "-ldma", "-lpad", "-o", elf.getPath()};
		return runLink(gcc, args, object, libraries);
	}
}

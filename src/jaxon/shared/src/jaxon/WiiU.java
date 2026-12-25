package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class WiiU extends ConsoleSDK
{
	private File gcc, script, library, packager;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/powerpc-eabi-gcc" + suffix);
		packager = require(root, "tools/bin/elf2rpl" + suffix);
		script = require(root, "wut/share/wut.ld");
		library = require(root, "wut/lib/libwut.a");
		require(tools, "powerpc-eabi/lib/libsysbase.a");
		require(tools, "powerpc-eabi/lib/libc.a");
		require(tools, "powerpc-eabi/lib/libm.a");
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		// Pass the wut.specs flags directly so the linker uses the configured devkitPro root.
		String[] args = {"-mcpu=750", "-meabi", "-mhard-float", "-T", script.getPath(),
				"-Wl,--gc-sections,--emit-relocs,--no-eh-frame-hdr,-z,nocopyreloc", object.getPath(),
				"-L" + library.getParentFile(), "-lwut", "-lm", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		return Host.run(packager, new String[]{elf.getPath(), output.getPath()});
	}
}

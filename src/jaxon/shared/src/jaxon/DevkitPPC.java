package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class DevkitPPC extends ConsoleSDK
{
	private final boolean wii;
	private File gcc, library, packager;

	DevkitPPC(boolean wii)
	{
		this.wii = wii;
	}

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/powerpc-eabi-gcc" + suffix);
		packager = require(root, "tools/bin/elf2dol" + suffix);
		require(tools, "powerpc-eabi/lib/crtmain.o");
		require(tools, "powerpc-eabi/lib/libogc_common.ld");
		require(tools, wii ? "powerpc-eabi/lib/rvl.ld" : "powerpc-eabi/lib/ogc.ld");
		require(tools, "powerpc-eabi/lib/libsysbase.a");
		require(tools, "powerpc-eabi/lib/libm.a");
		library = require(root, wii ? "libogc/lib/wii/libogc.a" : "libogc/lib/cube/libogc.a");

		if (wii)
		{
			require(root, "libogc/lib/wii/libwiiuse.a");
			require(root, "libogc/lib/wii/libbte.a");
		}
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		String path = "-L" + library.getParentFile();
		String[] args = wii ? new String[]{"-mrvl", "-mcpu=750", "-meabi", "-mhard-float", object.getPath(),
				path, "-lwiiuse", "-lbte", "-logc", "-lm", "-o", elf.getPath()} :
				new String[]{"-mogc", "-mcpu=750", "-meabi", "-mhard-float", object.getPath(),
						path, "-logc", "-lm", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		return Host.run(packager, new String[]{elf.getPath(), output.getPath()});
	}
}

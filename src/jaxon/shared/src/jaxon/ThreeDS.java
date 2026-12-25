package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class ThreeDS extends ConsoleSDK
{
	private File gcc, library, packager;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/arm-none-eabi-gcc" + suffix);
		packager = require(root, "tools/bin/3dsxtool" + suffix);
		library = require(root, "libctru/lib/libctru.a");
		require(tools, "arm-none-eabi/lib/3dsx.specs");
		require(tools, "arm-none-eabi/lib/3dsx.ld");
		require(tools, "arm-none-eabi/lib/armv6k/fpu/3dsx_crt0.o");
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		String[] args = {"-march=armv6k", "-mtune=mpcore", "-mfloat-abi=hard", "-mtp=soft", "-specs=3dsx.specs",
				object.getPath(), library.getPath(), "-lm", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		return Host.run(packager, new String[]{elf.getPath(), output.getPath()});
	}
}

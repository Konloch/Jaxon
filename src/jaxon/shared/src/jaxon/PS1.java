package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class PS1 extends ConsoleSDK
{
	private File gcc, script, library, packager;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/mipsel-none-elf-gcc" + suffix);
		packager = require(root, "bin/elf2x" + suffix);
		script = require(root, "lib/libpsn00b/ldscripts/exe.ld");
		library = new File(root, "lib/libpsn00b/release");
		require(library, "libpsxgpu_exe_nogprel.a");
		require(library, "libpsxetc_exe_nogprel.a");
		require(library, "libpsxapi_exe_nogprel.a");
		require(library, "libc_exe_nogprel.a");
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		// PSn00bSDK supplies the entry point and initializes the heap before calling main.
		String[] args = {"-march=r3000", "-mtune=r3000", "-mabi=32", "-msoft-float", "-G0", "-fno-pic", "-mno-abicalls",
				"-mno-gpopt", "-nostdlib", "-static", "-Wl,--gc-sections", "-T", script.getPath(), "-L" + library.getPath(),
				object.getPath(), "-Wl,--start-group", "-lpsxgpu_exe_nogprel", "-lpsxetc_exe_nogprel", "-lpsxapi_exe_nogprel",
				"-lc_exe_nogprel", "-lgcc", "-Wl,--end-group", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		return Host.run(packager, new String[]{"-q", elf.getPath(), output.getPath()});
	}
}

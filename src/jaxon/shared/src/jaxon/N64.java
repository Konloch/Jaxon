package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class N64 extends ConsoleSDK
{
	private File gcc, script, packager;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/mips64-elf-gcc" + suffix);
		packager = require(root, "bin/n64tool" + suffix);
		script = require(root, "mips64-elf/lib/n64.ld");
		require(root, "mips64-elf/lib/libdragon.a");
		require(root, "mips64-elf/lib/libdragonsys.a");
		require(tools, "mips64-elf/lib/libc.a");
		require(tools, "mips64-elf/lib/libm.a");
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		// libdragon and newlib reference each other during startup.
		String[] args = {"-march=vr4300", "-mtune=vr4300", "-mabi=o64", object.getPath(), "-L" + script.getParentFile(),
				"-Wl,--start-group", "-ldragon", "-lm", "-ldragonsys", "-lc", "-lgcc", "-Wl,--end-group",
				"-T", script.getPath(), "-Wl,--gc-sections,--wrap=__do_global_ctors,--strip-debug", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		String title = output.getName();
		if (title.endsWith(".z64"))
			title = title.substring(0, title.length() - 4);

		// n64tool writes a temporary ROM next to the final output.
		Host.checkPath(new File(output.getPath() + ".tmp"));
		return Host.run(packager, new String[]{"--title", title, "--toc", "--output", output.getPath(), "--align", "256", elf.getPath()});
	}
}

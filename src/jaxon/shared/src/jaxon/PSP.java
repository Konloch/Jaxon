package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class PSP extends ConsoleSDK
{
	private File gcc, fix, strip, sfo, pack, library;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/psp-gcc" + suffix);
		fix = require(tools, "bin/psp-fixup-imports" + suffix);
		strip = require(tools, "bin/psp-strip" + suffix);
		sfo = require(tools, "bin/mksfoex" + suffix);
		pack = require(tools, "bin/pack-pbp" + suffix);
		require(root, "psp/lib/crt0.o");
		require(root, "psp/lib/libc.a");
		library = require(root, "psp/sdk/lib/libpspdisplay.a");
		require(root, "psp/sdk/lib/libpspdebug.a");
		require(root, "psp/sdk/lib/libpspge.a");
		require(root, "psp/sdk/lib/libpspctrl.a");
		require(root, "psp/sdk/lib/libpspmodinfo.a");
		require(root, "psp/sdk/lib/libpspuser.a");
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		File metadata = new File(output.getPath() + ".sfo");
		File stripped = new File(output.getPath() + ".strip.elf");
		Host.checkPath(metadata);
		Host.checkPath(stripped);

		String[] args = {"-G0", "-L" + library.getParentFile(), object.getPath(), "-lpspdebug", "-lpspdisplay",
				"-lpspge", "-lpspctrl", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		status = Host.run(fix, new String[]{elf.getPath()});
		if (status != 0)
			return status;

		status = Host.run(strip, new String[]{elf.getPath(), "-o", stripped.getPath()});
		if (status != 0)
			return status;

		String title = output.getName();

		if (Jaxon.lower(title).equals("eboot.pbp") && output.getParentFile() != null)
			title = output.getParentFile().getName();
		else if (Jaxon.lower(title).endsWith(".pbp"))
			title = title.substring(0, title.length() - 4);

		status = Host.run(sfo, new String[]{title, metadata.getPath()});
		if (status != 0)
			return status;

		return Host.run(pack, new String[]{output.getPath(), metadata.getPath(), "NULL", "NULL", "NULL",
				"NULL", "NULL", stripped.getPath(), "NULL"});
	}
}

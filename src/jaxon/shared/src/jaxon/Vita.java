package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class Vita extends ConsoleSDK
{
	private File gcc, create, fself, sfo, packager;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/arm-vita-eabi-gcc" + suffix);
		create = require(tools, "bin/vita-elf-create" + suffix);
		fself = require(tools, "bin/vita-make-fself" + suffix);
		sfo = require(tools, "bin/vita-mksfoex" + suffix);
		packager = require(tools, "bin/vita-pack-vpk" + suffix);

		File library = new File(root, "arm-vita-eabi/lib");
		require(library, "crt0.o");
		require(library, "libc.a");
		require(library, "libSceDisplay_stub.a");
		require(library, "libSceCtrl_stub.a");
		require(library, "libSceTouch_stub.a");
		require(library, "libSceSysmem_stub.a");
		require(library, "libSceProcessmgr_stub.a");
		require(library, "libSceLibKernel_stub.a");
	}

	private static String appVersion(String version) throws IOException
	{
		if (version == null)
			return "01.00";

		// Vita's APP_VER stores two decimal digits each for major and minor.
		int dot = version.indexOf('.');
		String major = version.substring(0, dot), minor = version.substring(dot + 1, version.lastIndexOf('.'));
		if (major.length() > 2 || minor.length() > 2)
			throw new IOException("Vita requires major and minor versions below 100: " + version);

		return (major.length() == 1 ? "0" : "") + major + "." + (minor.length() == 1 ? "0" : "") + minor;
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		File velf = new File(output.getPath() + ".velf");
		File self = new File(output.getPath() + ".self");
		File param = new File(output.getPath() + ".sfo");
		Host.checkPath(velf);
		Host.checkPath(self);
		Host.checkPath(param);

		String title = output.getName();
		if (title.endsWith(".vpk"))
			title = title.substring(0, title.length() - 4);

		// Keep the nine-character title ID stable across rebuilds and version changes.
		String digits = "00000" + ((title.hashCode() & 0x7FFFFFFF) % 100000);
		String id = "JAXN" + digits.substring(digits.length() - 5);
		String app = appVersion(version);

		// Discard unused SDK sections but retain the relocations needed by vita-elf-create.
		String[] args = {"-Wl,--gc-sections,--emit-relocs", object.getPath(), "-lSceDisplay_stub", "-lSceCtrl_stub", "-lSceTouch_stub", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		status = Host.run(create, new String[]{elf.getPath(), velf.getPath()});
		if (status != 0)
			return status;

		status = Host.run(fself, new String[]{"-c", "-s", velf.getPath(), self.getPath()});
		if (status != 0)
			return status;

		status = Host.run(sfo, new String[]{"-s", "TITLE_ID=" + id, "-s", "APP_VER=" + app, title, param.getPath()});
		if (status != 0)
			return status;

		return Host.run(packager, new String[]{"-s", param.getPath(), "-b", self.getPath(), output.getPath()});
	}
}

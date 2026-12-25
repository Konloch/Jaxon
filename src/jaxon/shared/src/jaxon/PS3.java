package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class PS3 extends ConsoleSDK
{
	private File gcc;

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		gcc = require(tools, "bin/powerpc-eabi-gcc" + suffix);
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		String path = output.getPath();
		DeployFiles.write(new File(path + ".c"), WebRuntime.text("ps3/start.c"));
		DeployFiles.write(new File(path + ".S"), WebRuntime.text("ps3/ppu.S"));
		DeployFiles.write(new File(path + ".ld"), WebRuntime.text("ps3/ppu.ld"));

		// Resolve EABI helpers before switching the output container to ELF64.
		String[] args = {"-mcpu=cell", "-msdata=none", "-O2", "-ffreestanding", "-nostdlib", "-r",
				path + ".S", path + ".c", object.getPath(), "-lgcc", "-o", path + ".ppu.o"};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		return Host.run(gcc, new String[]{"-nostdlib", "-Wl,-m,elf64ppc,--no-warn-mismatch", "-T",
				path + ".ld", path + ".ppu.o", "-o", path});
	}
}

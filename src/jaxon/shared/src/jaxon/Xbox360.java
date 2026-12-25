package jaxon;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class Xbox360 extends ConsoleSDK
{
	private File gcc, script, sdk, library, python, packager;
	File renderer;

	void locate(File root, File tools, String suffix) throws IOException
	{
		String path = Host.environment("XSDK");
		sdk = path == null ? new File(root.getParentFile(), "xsdk") : new File(path);
		gcc = require(tools, "bin/powerpc-eabi-gcc" + suffix);
		script = require(sdk, "src/xsdk.ld");
		packager = require(sdk, "tools/elf2xex.py");
		python = python(suffix);
		library = new File(sdk, "build/jaxon/libjaxon.a");
		renderer = new File(sdk, "build/jaxon/awt");
	}

	private File python(String suffix) throws IOException
	{
		String path = Host.environment("PATH");
		boolean windows = suffix.equals(".exe");
		char separator = windows ? ';' : ':';

		if (path != null)
		{
			int start = 0;
			while (start < path.length())
			{
				int end = path.indexOf(separator, start);
				if (end < 0)
					end = path.length();

				File folder = new File(path.substring(start, end));
				File file = new File(folder, windows ? "python.exe" : "python3");
				if (folder.isAbsolute() && file.isFile())
					return file;

				start = end + 1;
			}
		}

		throw new IOException("Missing Python 3 on PATH for xsdk");
	}

	@Override
	void check(File root, File tools, String suffix) throws IOException
	{
		locate(root, tools, suffix);

		if (!library.isFile())
			throw new IOException("Run jaxon toolchain prepare xbox360 <Jaxon3D> from the Jaxon repository");
	}

	int prepare(File project, boolean readback) throws IOException
	{
		File source = new File("community-projects/libraries/stdlib/src/xbox360");
		File awt = require(project, "sdk/awt/shared/java/platform/AwtRenderer.java");
		File backend = require(project, "sdk/awt/xbox360/java/platform/DrawBackend.java");
		File generator = require(sdk, "tools/gen_imports.py");
		File table = require(sdk, "imports/imports.txt");
		File bin = gcc.getParentFile();
		String suffix = Host.separator().equals("\\") ? ".exe" : "";
		File ar = require(bin, "powerpc-eabi-ar" + suffix);
		File work = new File(library.getParentFile(), "runtime-" + Host.processId());
		File object = new File(work, "runtime.o");
		File archive = new File(work, "libjaxon.a");

		if (!renderer.isDirectory() && !renderer.mkdirs())
			throw new IOException("Cannot create " + renderer);

		String[] args = {"-r", "-nostdlib", "-mcpu=cell", "-maltivec", "-msdata=none", "-O2", "-DNDEBUG",
				"-ffunction-sections", "-fdata-sections", "-fno-optimize-sibling-calls", readback ? "-DJAXON_READBACK" : "-UJAXON_READBACK",
				"-I", source.getPath(), "-I", sdk + "/include", "-I", sdk + "/src", "-I", sdk + "/tests",
				require(source, "start.c").getPath(), require(source, "swap.S").getPath(),
				require(project, "native/xbox360/awt.c").getPath(), sdk + "/src/gpu.c", sdk + "/src/gpu_setup.c",
				sdk + "/src/gpu_draw.c", sdk + "/src/gpu_resolve.c", sdk + "/src/gpu_constants.c", sdk + "/src/gpu_tiles.c",
				sdk + "/src/microcode.c", sdk + "/src/shader.c", sdk + "/src/texture.c", sdk + "/src/texture_layout.c",
				sdk + "/src/tiled.c", "-o", object.getPath()};

		if (!work.mkdir())
			throw new IOException("Cannot create " + work);

		try
		{
			int status = Host.run(gcc, args);
			if (status != 0)
				return status;

			status = Host.run(python, new String[]{generator.getPath(), table.getPath(), work.getPath()});
			if (status != 0)
				return status;

			// The linker selects only the SDK imports referenced by the title.
			SourcePaths objects = new SourcePaths();
			objects.append("rcs");
			objects.append(archive.getPath());
			objects.append(object.getPath());

			for (File file : work.listFiles())
			{
				String name = file.getName();
				if (!name.endsWith(".S"))
					continue;

				File stub = new File(work, name.substring(0, name.length() - 2) + ".o");
				status = Host.run(gcc, new String[]{"-c", "-mcpu=cell", "-Wa,-mregnames", file.getPath(), "-o", stub.getPath()});
				if (status != 0)
					return status;

				objects.append(stub.getPath());
			}

			status = Host.run(ar, objects.array());
			if (status != 0)
				return status;

			Files.copy(awt.toPath(), new File(renderer, awt.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
			Files.copy(backend.toPath(), new File(renderer, backend.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
			Files.move(archive.toPath(), library.toPath(), StandardCopyOption.REPLACE_EXISTING);
			return 0;
		}
		finally
		{
			for (File file : work.listFiles())
				file.delete();

			work.delete();
		}
	}

	@Override
	int link(File output, File object, File elf, String version, String[] libraries) throws IOException
	{
		String[] args = {"-mcpu=cell", "-msdata=none", "-nostdlib", "-Wl,--gc-sections,--wrap=VdSwap", "-T", script.getPath(),
				object.getPath(), "-Wl,--start-group", library.getPath(), "-lm", "-lc", "-lgcc", "-Wl,--end-group", "-o", elf.getPath()};
		int status = runLink(gcc, args, object, libraries);
		if (status != 0)
			return status;

		return Host.run(python, new String[]{packager.getPath(), "--title-name", output.getName(), elf.getPath(), output.getPath()});
	}
}

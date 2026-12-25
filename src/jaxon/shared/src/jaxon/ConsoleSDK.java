package jaxon;

import java.io.File;
import java.io.IOException;

/**
 * @author Konloch
 * @date 12/18/2026
 */
abstract class ConsoleSDK
{
	File require(File root, String path) throws IOException
	{
		File file = new File(root, path);
		if (!file.isFile())
			throw new IOException("Missing SDK file " + file);

		return file;
	}

	abstract void check(File root, File tools, String suffix) throws IOException;

	abstract int link(File output, File object, File elf, String version, String[] libraries) throws IOException;

	static int runLink(File gcc, String[] args, File object, String[] libraries) throws IOException
	{
		if (libraries == null || libraries.length == 0)
			return Host.run(gcc, args);

		// Project archives resolve references from the object and may depend on SDK libraries.
		String path = object.getPath();
		int index = 0;
		while (index < args.length && !args[index].equals(path))
			index++;

		if (index == args.length)
			throw new IOException("Missing linker input " + path);

		index++;
		String[] command = new String[args.length + libraries.length];
		System.arraycopy(args, 0, command, 0, index);
		System.arraycopy(libraries, 0, command, index, libraries.length);
		System.arraycopy(args, index, command, index + libraries.length, args.length - index);
		return Host.run(gcc, command);
	}
}

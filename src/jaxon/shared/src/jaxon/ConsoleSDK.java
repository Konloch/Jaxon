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

	abstract int link(File output, File object, File elf, String version) throws IOException;
}

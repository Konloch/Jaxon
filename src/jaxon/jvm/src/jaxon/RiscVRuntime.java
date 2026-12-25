package jaxon;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class RiscVRuntime
{
	static final byte[] source = read();

	private static byte[] read()
	{
		String path = "src/jaxon/runtime/riscv/rte/SoftFloat.java";
		File root = Host.executable().getParentFile();
		File file = new File(root == null ? null : root.getParentFile(), path);

		if (!file.isFile())
			file = new File(path);

		try
		{
			return Files.readAllBytes(file.toPath());
		}
		catch (IOException e)
		{
			throw new IllegalArgumentException("Could not read " + file.getPath(), e);
		}
	}
}

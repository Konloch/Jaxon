package jaxon;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class MicroSources
{
	static final byte[] objectSource = read("java/lang/Object.java");
	static final byte[] stringSource = read("java/lang/String.java");
	static final byte[] sArraySource = read("rte/SArray.java");
	static final byte[] sClassDescSource = read("rte/SClassDesc.java");
	static final byte[] sIntfDescSource = read("rte/SIntfDesc.java");
	static final byte[] sIntfMapSource = read("rte/SIntfMap.java");
	static final byte[] sMthdBlockSource = read("rte/SMthdBlock.java");
	static final byte[] dynamicRuntimeSource = read("rte/DynamicRuntime.java");
	static final byte[] overrideSource = read("java/lang/Override.java");
	static final byte[] structSource = read("java/lang/STRUCT.java");

	private static byte[] read(String name)
	{
		String path = "community-projects/libraries/stdlib-micro/src/" + name;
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

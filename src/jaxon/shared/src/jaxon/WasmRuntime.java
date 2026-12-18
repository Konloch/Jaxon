package jaxon;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * @author Konloch
 * @date 12/16/2026
 */
class WasmRuntime
{
	static final String PREFIX = "<wasm>/";
	private static final String KERNEL = PREFIX + "Kernel.java";

	static void starter(File root, boolean html, boolean window) throws IOException
	{
		File src = new File(root, "src/app");
		if (!src.isDirectory() && !src.mkdirs())
			throw new IOException("Could not create " + src.getPath());

		if (window)
		{
			DeployFiles.write(new File(src, "Main.java"), WebRuntime.text("js/starter/app/Main.java"));
			return;
		}

		String source = "package app;\n\npublic class Main\n{\n";
		source += "\tpublic static void main(String[] args)\n\t{\n";

		if (html)
			source += "\t\tSystem.out.println(\"Hello from Jaxon!\");\n";
		else
			source += "\t\tadd(20, 22);\n";

		source += "\t}\n\n";
		source += "\t@Export\n\tpublic static int add(int x, int y)\n\t{\n\t\treturn x + y;\n\t}\n}\n";
		DeployFiles.write(new File(src, "Main.java"), source);
	}

	static void sources(SourcePaths paths, boolean wasi, boolean wide)
	{
		paths.add(KERNEL);
		WasmLang.sources(paths, wasi, wide);
	}

	static byte[] read(String path, String mainClass, boolean wasi)
	{
		if (!path.equals(KERNEL))
			return WasmLang.read(path);

		String source = "package kernel; public class Kernel { public static void main() {";

		if (wasi)
			source += "} @Export public static void _start() { MAGIC.doStaticInit(); " + mainClass + ".main(rte.WasmSystem.arguments()); }";
		else
			source += " MAGIC.doStaticInit(); }";

		if (!wasi && mainClass != null)
			source += " @Export public static void _start() { " + mainClass + ".main(new String[0]); }";

		return (source + " }").getBytes(StandardCharsets.UTF_8);
	}
}

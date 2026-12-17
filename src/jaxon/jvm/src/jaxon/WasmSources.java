package jaxon;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * @author Konloch
 * @date 12/16/2026
 */
class WasmSources
{
	static byte[] read()
	{
		String source = Host.environment("JAXON_WASM_SOURCES");
		File file = source == null ? new File(Host.executable(), "wasm_lang.bib") : new File(source);

		if (source == null && !file.isFile())
		{
			File build = Host.executable().getParentFile();
			if (build != null && build.getParentFile() != null)
				file = new File(build.getParentFile(), "src/jaxon/native/src/wasm_lang.bib");
		}

		try
		{
			return Files.readAllBytes(file.toPath());
		}
		catch (IOException e)
		{
			throw new IllegalArgumentException("Could not read " + file.getPath() + ". Set JAXON_WASM_SOURCES to wasm_lang.bib.", e);
		}
	}
}

package java.nio.file;

import java.io.File;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Paths
{
	public static Path get(String path)
	{
		return new File(path).toPath();
	}
}

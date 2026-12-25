package java.nio.file;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Paths
{
	public static Path get(String path)
	{
		return new Path(path);
	}
}

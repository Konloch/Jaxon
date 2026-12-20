package java.internal;

import java.nio.file.InvalidPathException;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public final class PathSyntax
{
	private PathSyntax()
	{
	}

	public static boolean isWindowsSeparator(char c)
	{
		return c == '\\' || c == '/';
	}

	public static boolean hasDrive(String path, int start)
	{
		if (start + 1 >= path.length() || path.charAt(start + 1) != ':')
			return false;

		char c = path.charAt(start);
		return c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z';
	}

	public static boolean isUNC(String path)
	{
		return path.length() > 1 && isWindowsSeparator(path.charAt(0)) && isWindowsSeparator(path.charAt(1));
	}

	public static String stripWindowsPrefix(String path, boolean strict)
	{
		if (!path.startsWith("\\\\?\\"))
			return path;

		if (path.startsWith("\\\\?\\UNC\\"))
			return "\\\\" + path.substring(8);

		path = path.substring(4);

		if (strict && (!hasDrive(path, 0) || path.length() < 3 || !isWindowsSeparator(path.charAt(2))))
			throw new InvalidPathException(path, "Long path prefix can only be used with an absolute path");

		return path;
	}
}

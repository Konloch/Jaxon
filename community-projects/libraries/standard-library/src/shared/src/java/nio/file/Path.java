package java.nio.file;

import java.io.*;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Path
{
	private static final String INVALID_WINDOWS_CHARS = "<>:\"|?*";
	private final File file;
	private final boolean uncRoot;

	public Path(File file)
	{
		// File.rename can change a File's path after this Path is used as a key.
		this(file.getPath());
	}

	Path(String path)
	{
		if (path == null)
			throw new NullPointerException("Path is null");

		if (Platform.fileSystem().separator() == '\\')
		{
			if (path.startsWith("\\\\?\\"))
			{
				if (path.startsWith("\\\\?\\UNC\\"))
					path = "\\\\" + path.substring(8);
				else
				{
					path = path.substring(4);

					if (!hasDrive(path) || path.length() < 3 || !isSeparator(path.charAt(2)))
						throw new InvalidPathException(path, "Long path prefix can only be used with an absolute path");
				}
			}

			uncRoot = checkWindowsPath(path);
		}
		else
		{
			if (path.indexOf((char) 0) >= 0)
				throw new InvalidPathException(path, "Nul character not allowed");

			uncRoot = false;
		}

		file = new File(path);
	}

	private static boolean isSeparator(char c)
	{
		return c == '\\' || c == '/';
	}

	private static boolean hasDrive(String path)
	{
		if (path.length() < 2 || path.charAt(1) != ':')
			return false;

		char first = path.charAt(0);
		return first >= 'A' && first <= 'Z' || first >= 'a' && first <= 'z';
	}

	private static boolean checkWindowsPath(String path)
	{
		int length = path.length();
		// Windows counts the root separator when reporting an invalid path component.
		int offset = length > 0 && isSeparator(path.charAt(0)) ? 1 : 0;
		boolean unc = offset == 1 && length > 1 && isSeparator(path.charAt(1));

		int components = 0;
		for (int i = hasDrive(path) ? 2 : 0; i < length; i++)
		{
			char c = path.charAt(i);

			if (isSeparator(c))
				continue;

			if (c < 32 || INVALID_WINDOWS_CHARS.indexOf(c) >= 0)
			{
				if (unc && components < 2)
					throw new InvalidPathException(path, "Illegal character [" + c + "] in path", i);

				throw new InvalidPathException(path, "Illegal char <" + c + ">", i + offset);
			}

			if (i + 1 == length || isSeparator(path.charAt(i + 1)))
			{
				if (c == ' ')
					throw new InvalidPathException(path, "Trailing char < >", i + offset);

				components++;
			}
		}

		if (unc && components == 0)
			throw new InvalidPathException(path, "UNC path is missing hostname");

		if (unc && components == 1)
			throw new InvalidPathException(path, "UNC path is missing sharename");

		return unc && components == 2;
	}

	public File toFile()
	{
		return new File(file.getPath());
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Path && file.equals(((Path) other).file);
	}

	@Override
	public int hashCode()
	{
		return file.hashCode();
	}

	@Override
	public String toString()
	{
		return uncRoot ? file.getPath() + "\\" : file.getPath();
	}

	public boolean isAbsolute()
	{
		return file.isAbsolute();
	}

	public Path toRealPath() throws IOException
	{
		return new File(java.platform.Platform.files().realPath(file)).toPath();
	}
}

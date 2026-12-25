package java.nio.file;

import java.internal.PathSyntax;
import java.io.*;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Path
{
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

		if (Platform.separator() == '\\')
		{
			path = PathSyntax.stripWindowsPrefix(path, true);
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

	private static boolean checkWindowsPath(String path)
	{
		String invalid = "<>:\"|?*";
		int length = path.length();

		// Windows counts the root separator when reporting an invalid path component.
		int offset = length > 0 && PathSyntax.isWindowsSeparator(path.charAt(0)) ? 1 : 0;
		boolean unc = PathSyntax.isUNC(path);

		int components = 0;
		for (int i = PathSyntax.hasDrive(path, 0) ? 2 : 0; i < length; i++)
		{
			char c = path.charAt(i);

			if (PathSyntax.isWindowsSeparator(c))
				continue;

			if (c < 32 || invalid.indexOf(c) >= 0)
			{
				if (unc && components < 2)
					throw new InvalidPathException(path, "Illegal character [" + c + "] in path", i);

				throw new InvalidPathException(path, "Illegal char <" + c + ">", i + offset);
			}

			if (i + 1 == length || PathSyntax.isWindowsSeparator(path.charAt(i + 1)))
			{
				if (c == ' ' && (!unc || components >= 2))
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
		return new File(Platform.fileSystem().operations().realPath(file)).toPath();
	}
}

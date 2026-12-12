package java.nio.file;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Path
{
	private final File file;

	public Path(File file)
	{
		this.file = file;
	}

	public File toFile()
	{
		return file;
	}

	public String toString()
	{
		return file.getPath();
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

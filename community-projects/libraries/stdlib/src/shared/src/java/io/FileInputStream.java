package java.io;

import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class FileInputStream extends InputStream
{
	private InputStream stream;

	public FileInputStream(String path) throws FileNotFoundException
	{
		this(new File(path));
	}

	public FileInputStream(File file) throws FileNotFoundException
	{
		if (file == null)
			throw new NullPointerException("File is null");
		try
		{
			stream = Platform.fileSystem().read(file.getPath());
		}
		catch (IOException e)
		{
			throw new FileNotFoundException(file.getPath());
		}
	}

	@Override
	public int read() throws IOException
	{
		return stream.read();
	}

	@Override
	public int read(byte[] dest, int destPos, int length) throws IOException
	{
		if (length == 0)
		{
			checkRange(dest, destPos, length);
			return 0;
		}

		return stream.read(dest, destPos, length);
	}

	@Override
	public long skip(long n) throws IOException
	{
		return stream.skip(n);
	}

	@Override
	public int available() throws IOException
	{
		return stream.available();
	}

	@Override
	public void mark(int readlimit)
	{
	}

	@Override
	public void reset() throws IOException
	{
		stream.reset();
	}

	@Override
	public boolean markSupported()
	{
		return false;
	}

	@Override
	public void close() throws IOException
	{
		stream.close();
	}
}

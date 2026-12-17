package java.io;

import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class FileOutputStream extends OutputStream
{
	private OutputStream stream;

	public FileOutputStream(String path) throws FileNotFoundException
	{
		this(path, false);
	}

	public FileOutputStream(String path, boolean append) throws FileNotFoundException
	{
		this(new File(path), append);
	}

	public FileOutputStream(File file) throws FileNotFoundException
	{
		this(file, false);
	}

	public FileOutputStream(File file, boolean append) throws FileNotFoundException
	{
		if (file == null)
			throw new NullPointerException("File is null");

		String path = file.getPath();

		if (path == null)
			throw new NullPointerException("Path is null");

		try
		{
			stream = Platform.fileSystem().openOutputStream(path, append);
		}
		catch (IOException e)
		{
			throw new FileNotFoundException(path);
		}
	}

	@Override
	public void write(int b) throws IOException
	{
		stream.write(b);
	}

	@Override
	public void write(byte[] b, int off, int len) throws IOException
	{
		stream.write(b, off, len);
	}

	@Override
	public void flush() throws IOException
	{
		stream.flush();
	}

	@Override
	public void close() throws IOException
	{
		stream.close();
	}
}

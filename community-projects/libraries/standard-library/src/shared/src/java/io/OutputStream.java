package java.io;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public abstract class OutputStream implements Closeable, Flushable
{
	public abstract void write(int b) throws IOException;

	public void write(byte[] b) throws IOException
	{
		if (b == null)
			throw new NullPointerException("Buffer is null");
		write(b, 0, b.length);
	}
	
	public void write(byte[] b, int off, int len) throws IOException
	{
		InputStream.checkRange(b, off, len);
		for (int i = 0; i < len; i++)
			write(b[off + i]);
	}
	
	public void flush() throws IOException
	{
	}
	
	public void close() throws IOException
	{
	}
}

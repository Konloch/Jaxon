package java.io;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public abstract class InputStream implements Closeable
{
	private byte[] skipBuffer;

	public abstract int read() throws IOException;
	
	public int read(byte[] dest, int destPos, int length) throws IOException
	{
		checkRange(dest, destPos, length);
		if (length == 0)
			return 0;

		int b = read();
		if (b < 0)
			return -1;
		dest[destPos] = (byte) b;
		int count = 1;
		try
		{
			while (count < length && (b = read()) >= 0)
				dest[destPos + count++] = (byte) b;
		}
		catch (IOException ignored)
		{
		}
		return count;
	}

	static void checkRange(byte[] b, int off, int len)
	{
		if (b == null)
			throw new NullPointerException("Buffer is null");
		if (off < 0 || len < 0 || off > b.length - len)
			throw new IndexOutOfBoundsException("Invalid buffer range");
	}
	
	public int read(byte[] dest) throws IOException
	{
		if (dest == null)
			throw new NullPointerException("Buffer is null");
		return read(dest, 0, dest.length);
	}
	
	public long skip(long n) throws IOException
	{
		if (n <= 0)
			return 0;
		if (skipBuffer == null)
			skipBuffer = new byte[2048];
		long remaining = n;
		while (remaining > 0)
		{
			int len = (int) Math.min(remaining, skipBuffer.length);
			int count = read(skipBuffer, 0, len);
			if (count <= 0)
				break;
			remaining -= count;
		}
		return n - remaining;
	}
	
	public int available() throws IOException
	{
		return 0;
	}
	
	public void mark(int readlimit)
	{
	}
	
	public void reset() throws IOException
	{
		throw new IOException("Mark/reset not supported");
	}
	
	public boolean markSupported()
	{
		return false;
	}
	
	public void close() throws IOException
	{
	}
}

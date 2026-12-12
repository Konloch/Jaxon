package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class FilterInputStream extends InputStream
{
	protected volatile InputStream in;

	protected FilterInputStream(InputStream in)
	{
		this.in = in;
	}

	@Override
	public int read() throws IOException
	{
		return in.read();
	}

	@Override
	public int read(byte[] b, int off, int len) throws IOException
	{
		return in.read(b, off, len);
	}

	@Override
	public long skip(long n) throws IOException
	{
		return in.skip(n);
	}

	@Override
	public int available() throws IOException
	{
		return in.available();
	}

	@Override
	public void mark(int readlimit)
	{
		in.mark(readlimit);
	}

	@Override
	public void reset() throws IOException
	{
		in.reset();
	}

	@Override
	public boolean markSupported()
	{
		return in.markSupported();
	}

	@Override
	public void close() throws IOException
	{
		in.close();
	}
}

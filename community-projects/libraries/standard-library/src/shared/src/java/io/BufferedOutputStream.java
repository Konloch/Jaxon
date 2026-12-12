package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class BufferedOutputStream extends FilterOutputStream
{
	protected byte[] buf;
	protected int count;

	public BufferedOutputStream(OutputStream out)
	{
		this(out, 8192);
	}

	public BufferedOutputStream(OutputStream out, int size)
	{
		super(out);
		if (size <= 0)
			throw new IllegalArgumentException("Invalid buffer size");
		buf = new byte[size];
	}

	private void flushBuffer() throws IOException
	{
		if (count > 0)
		{
			out.write(buf, 0, count);
			count = 0;
		}
	}

	@Override
	public void write(int b) throws IOException
	{
		if (count == buf.length)
			flushBuffer();
		buf[count++] = (byte) b;
	}

	@Override
	public void write(byte[] b, int off, int len) throws IOException
	{
		InputStream.checkRange(b, off, len);
		if (len >= buf.length)
		{
			flushBuffer();
			out.write(b, off, len);
			return;
		}
		if (len > buf.length - count)
			flushBuffer();
		Arrays.copy(b, off, buf, count, len);
		count += len;
	}

	@Override
	public void flush() throws IOException
	{
		flushBuffer();
		out.flush();
	}
}

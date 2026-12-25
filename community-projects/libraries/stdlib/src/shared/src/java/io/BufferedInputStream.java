package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class BufferedInputStream extends FilterInputStream
{
	protected volatile byte[] buf;
	protected int count;
	protected int pos;
	protected int markpos = -1;
	protected int marklimit;

	public BufferedInputStream(InputStream in)
	{
		this(in, 8192);
	}

	public BufferedInputStream(InputStream in, int size)
	{
		super(in);
		if (size <= 0)
			throw new IllegalArgumentException("Invalid buffer size");
		buf = new byte[size];
	}

	private void checkOpen() throws IOException
	{
		if (buf == null || in == null)
			throw new IOException("Stream closed");
	}

	private void fill() throws IOException
	{
		if (markpos < 0)
			pos = 0;
		else if (pos == buf.length)
		{
			if (markpos > 0)
			{
				pos -= markpos;
				Arrays.copy(buf, markpos, buf, 0, pos);
				markpos = 0;
			}
			else if (pos >= marklimit)
			{
				markpos = -1;
				pos = 0;
			}
			else
			{
				int size = pos > marklimit / 2 ? marklimit : pos * 2;
				byte[] bigger = new byte[size];
				Arrays.copy(buf, 0, bigger, 0, pos);
				buf = bigger;
			}
		}
		count = pos;
		int n = in.read(buf, pos, buf.length - pos);
		if (n > 0)
			count += n;
	}

	@Override
	public int read() throws IOException
	{
		checkOpen();
		if (pos >= count)
		{
			fill();
			if (pos >= count)
				return -1;
		}
		return buf[pos++] & 255;
	}

	@Override
	public int read(byte[] b, int off, int len) throws IOException
	{
		checkOpen();
		checkRange(b, off, len);

		int total = 0;
		while (total < len)
		{
			int n = count - pos;

			if (n <= 0 && markpos < 0 && len - total >= buf.length)
				n = in.read(b, off + total, len - total);
			else
			{
				if (n <= 0)
				{
					fill();
					n = count - pos;
				}

				if (n > 0)
				{
					n = Math.min(n, len - total);
					Arrays.copy(buf, pos, b, off + total, n);
					pos += n;
				}
				else
					n = -1;
			}

			if (n <= 0)
				return total == 0 ? n : total;

			total += n;
			if (total == len)
				break;

			checkOpen();
			if (in.available() == 0)
				break;
		}

		return total;
	}

	@Override
	public long skip(long n) throws IOException
	{
		checkOpen();
		if (n <= 0)
			return 0;
		if (pos == count)
		{
			if (markpos < 0)
				return in.skip(n);
			fill();
		}
		int skipped = (int) Math.min(n, count - pos);
		pos += skipped;
		return (long) skipped;
	}

	@Override
	public int available() throws IOException
	{
		checkOpen();
		int buffered = count - pos;
		return buffered + Math.min(in.available(), 0x7FFFFFFF - buffered);
	}

	@Override
	public void mark(int readlimit)
	{
		marklimit = readlimit;
		markpos = pos;
	}

	@Override
	public void reset() throws IOException
	{
		checkOpen();
		if (markpos < 0)
			throw new IOException("Invalid mark");
		pos = markpos;
	}

	@Override
	public boolean markSupported()
	{
		return true;
	}

	@Override
	public void close() throws IOException
	{
		InputStream stream = in;
		buf = null;
		in = null;
		if (stream != null)
			stream.close();
	}
}

package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class DataOutputStream extends FilterOutputStream implements DataOutput
{
	protected int written;
	private byte[] buffer = new byte[128];

	public DataOutputStream(OutputStream out)
	{
		super(out);
	}

	private void count(int n)
	{
		written += Math.min(n, 0x7FFFFFFF - written);
	}

	private void writeValue(int b) throws IOException
	{
		out.write(b);
		count(1);
	}

	private void writeBuffer(int len) throws IOException
	{
		out.write(buffer, 0, len);
		count(len);
	}

	@Override
	public void write(int b) throws IOException
	{
		writeValue(b);
	}

	@Override
	public void write(byte[] b, int off, int len) throws IOException
	{
		out.write(b, off, len);
		count(len);
	}

	public final int size()
	{
		return written;
	}

	public final void writeBoolean(boolean v) throws IOException
	{
		writeValue(v ? 1 : 0);
	}

	public final void writeByte(int v) throws IOException
	{
		writeValue(v);
	}

	public final void writeShort(int v) throws IOException
	{
		buffer[0] = (byte) (v >>> 8);
		buffer[1] = (byte) v;
		writeBuffer(2);
	}

	public final void writeChar(int v) throws IOException
	{
		writeShort(v);
	}

	public final void writeInt(int v) throws IOException
	{
		buffer[0] = (byte) (v >>> 24);
		buffer[1] = (byte) (v >>> 16);
		buffer[2] = (byte) (v >>> 8);
		buffer[3] = (byte) v;
		writeBuffer(4);
	}

	public final void writeLong(long v) throws IOException
	{
		for (int i = 7; i >= 0; i--)
		{
			buffer[i] = (byte) v;
			v >>>= 8;
		}
		writeBuffer(8);
	}

	public final void writeFloat(float v) throws IOException
	{
		int bits = MAGIC.rMem32(MAGIC.addr(v));
		if ((bits & 0x7FFFFFFF) > 0x7F800000)
			bits = 0x7FC00000;
		writeInt(bits);
	}

	public final void writeDouble(double v) throws IOException
	{
		long bits = MAGIC.rMem64(MAGIC.addr(v));
		if ((bits & 0x7FFFFFFFFFFFFFFFL) > 0x7FF0000000000000L)
			bits = 0x7FF8000000000000L;
		writeLong(bits);
	}

	public final void writeBytes(String s) throws IOException
	{
		if (s == null)
			throw new NullPointerException("String is null");

		for (int i = 0; i < s.length();)
		{
			int n = Math.min(buffer.length, s.length() - i);
			for (int j = 0; j < n; j++)
				buffer[j] = (byte) s.charAt(i++);

			out.write(buffer, 0, n);
		}

		count(s.length());
	}

	public final void writeChars(String s) throws IOException
	{
		if (s == null)
			throw new NullPointerException("String is null");

		for (int i = 0; i < s.length();)
		{
			int n = Math.min(buffer.length / 2, s.length() - i);
			for (int j = 0; j < n * 2;)
			{
				char c = s.charAt(i++);
				buffer[j++] = (byte) (c >>> 8);
				buffer[j++] = (byte) c;
			}

			out.write(buffer, 0, n * 2);
		}

		// Count each byte separately to avoid overflowing the doubled length.
		count(s.length());
		count(s.length());
	}

	public final void writeUTF(String s) throws IOException
	{
		if (s == null)
			throw new NullPointerException("String is null");
		int length = 0;
		for (int i = 0; i < s.length(); i++)
		{
			char c = s.charAt(i);
			length += c > 0 && c < 128 ? 1 : c < 2048 ? 2 : 3;
			if (length > 65535)
				throw new UTFDataFormatException("Encoded string too long");
		}

		if (buffer.length < length + 2)
			buffer = new byte[length + 2];
		buffer[0] = (byte) (length >>> 8);
		buffer[1] = (byte) length;
		int pos = 2;
		for (int i = 0; i < s.length(); i++)
		{
			char c = s.charAt(i);
			if (c > 0 && c < 128)
				buffer[pos++] = (byte) c;
			else
			{
				if (c < 2048)
					buffer[pos++] = (byte) (0xC0 | (c >>> 6));
				else
				{
					buffer[pos++] = (byte) (0xE0 | (c >>> 12));
					buffer[pos++] = (byte) (0x80 | ((c >>> 6) & 63));
				}
				buffer[pos++] = (byte) (0x80 | (c & 63));
			}
		}
		write(buffer, 0, pos);
	}
}

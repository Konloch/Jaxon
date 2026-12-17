package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class DataInputStream extends FilterInputStream
{
	private byte[] bytes = new byte[80];

	public DataInputStream(InputStream in)
	{
		super(in);
	}

	@Override
	public final int read(byte[] dest, int off, int len) throws IOException
	{
		return in.read(dest, off, len);
	}

	public final void readFully(byte[] b) throws IOException
	{
		if (b == null)
			throw new NullPointerException("Buffer is null");
		readFully(b, 0, b.length);
	}

	public final void readFully(byte[] b, int off, int len) throws IOException
	{
		checkRange(b, off, len);
		while (len > 0)
		{
			int n = in.read(b, off, len);
			if (n < 0)
				throw new EOFException();
			if (n == 0)
			{
				b[off] = (byte) readUnsignedByte();
				n = 1;
			}
			off += n;
			len -= n;
		}
	}

	public final int readUnsignedByte() throws IOException
	{
		int b = in.read();
		if (b < 0)
			throw new EOFException();
		return b;
	}

	public final int readUnsignedShort() throws IOException
	{
		int high = readUnsignedByte();
		return (high << 8) | readUnsignedByte();
	}

	public final int readInt() throws IOException
	{
		int high = readUnsignedShort();
		return (high << 16) | readUnsignedShort();
	}

	public final long readLong() throws IOException
	{
		readFully(bytes, 0, 8);

		long value = 0;
		for (int i = 0; i < 8; i++)
			value = (value << 8) | (bytes[i] & 255);

		return value;
	}

	public final String readUTF() throws IOException
	{
		int length = readUnsignedShort();
		if (bytes.length < length)
			bytes = new byte[length];
		readFully(bytes, 0, length);

		char[] chars = new char[length];
		int count = 0;
		for (int i = 0; i < length;)
		{
			int c = bytes[i++] & 255;
			if (c < 128)
				chars[count++] = (char) c;
			else if ((c & 0xE0) == 0xC0 && i < length && (bytes[i] & 0xC0) == 0x80)
				chars[count++] = (char) (((c & 31) << 6) | (bytes[i++] & 63));
			else if ((c & 0xF0) == 0xE0 && i + 1 < length && (bytes[i] & 0xC0) == 0x80 && (bytes[i + 1] & 0xC0) == 0x80)
			{
				chars[count++] = (char) (((c & 15) << 12) | ((bytes[i] & 63) << 6) | (bytes[i + 1] & 63));
				i += 2;
			}
			else
				throw new UTFDataFormatException("Malformed modified UTF-8");
		}
		return new String(chars, 0, count);
	}
}

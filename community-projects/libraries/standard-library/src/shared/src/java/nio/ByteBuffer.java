package java.nio;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class ByteBuffer
{
	private final byte[] data;
	private int pos;
	private ByteOrder order = ByteOrder.BIG_ENDIAN;

	private ByteBuffer(byte[] data)
	{
		if (data == null)
			throw new NullPointerException("Missing buffer array");

		this.data = data;
	}

	public static ByteBuffer wrap(byte[] data)
	{
		return new ByteBuffer(data);
	}

	public static ByteBuffer allocate(int capacity)
	{
		if (capacity < 0)
			throw new IllegalArgumentException("Negative capacity");

		return wrap(new byte[capacity]);
	}

	public ByteBuffer order(ByteOrder order)
	{
		this.order = order == ByteOrder.BIG_ENDIAN ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
		return this;
	}

	public ByteOrder order()
	{
		return order;
	}

	public byte[] array()
	{
		return data;
	}

	public int position()
	{
		return pos;
	}

	public ByteBuffer position(int next)
	{
		if (next < 0 || next > data.length)
			throw new IllegalArgumentException("Invalid buffer position");

		pos = next;
		return this;
	}

	public ByteBuffer put(byte value)
	{
		if (pos == data.length)
			throw new BufferOverflowException();

		data[pos++] = value;
		return this;
	}

	public ByteBuffer put(byte[] value)
	{
		return put(value, 0, value.length);
	}

	public ByteBuffer put(byte[] value, int offset, int length)
	{
		if (value == null)
			throw new NullPointerException("Missing buffer array");

		if (offset < 0 || length < 0 || offset > value.length - length)
			throw new IndexOutOfBoundsException("Invalid buffer range");

		if (length > data.length - pos)
			throw new BufferOverflowException();

		Arrays.copy(value, offset, data, pos, length);
		pos += length;

		return this;
	}

	public ByteBuffer putShort(short value)
	{
		return number(value, 2);
	}

	public ByteBuffer putInt(int value)
	{
		return number(value, 4);
	}

	public ByteBuffer putLong(long value)
	{
		return number(value, 8);
	}

	public ByteBuffer putInt(int index, int value)
	{
		if (index < 0 || index > data.length - 4)
			throw new IndexOutOfBoundsException("Invalid buffer index");

		int saved = pos;
		pos = index;
		putInt(value);
		pos = saved;
		return this;
	}

	private ByteBuffer number(long value, int size)
	{
		if (size > data.length - pos)
			throw new BufferOverflowException();

		for (int i = 0; i < size; i++)
		{
			int offset = order == ByteOrder.LITTLE_ENDIAN ? i : size - 1 - i;
			data[pos + offset] = (byte) value;
			value >>>= 8;
		}

		pos += size;
		return this;
	}

	public long getLong(int index)
	{
		if (index < 0 || index > data.length - 8)
			throw new IndexOutOfBoundsException("Invalid buffer index");

		long value = 0;
		for (int i = 0; i < 8; i++)
		{
			int offset = order == ByteOrder.BIG_ENDIAN ? i : 7 - i;
			value = (value << 8) | (long) (data[index + offset] & 255);
		}

		return value;
	}

	@Override
	public boolean equals(Object other)
	{
		if (this == other)
			return true;

		if (!(other instanceof ByteBuffer))
			return false;

		ByteBuffer buffer = (ByteBuffer) other;
		int length = data.length - pos;

		if (length != buffer.data.length - buffer.pos)
			return false;

		for (int i = 0; i < length; i++)
			if (data[pos + i] != buffer.data[buffer.pos + i])
				return false;

		return true;
	}

	@Override
	public int hashCode()
	{
		int hash = 1;
		for (int i = data.length - 1; i >= pos; i--)
			hash = 31 * hash + data[i];

		return hash;
	}
}

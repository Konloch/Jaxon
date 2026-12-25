package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class Byte extends Number implements Comparable<Byte>
{
	public static final byte MIN_VALUE = -128;
	public static final byte MAX_VALUE = 127;
	public static final int SIZE = 8;
	public static final int BYTES = 1;
	private static Byte[] cache;
	private final byte value;

	public Byte(byte value)
	{
		this.value = value;
	}

	public Byte(String value)
	{
		this.value = parseByte(value);
	}

	@Override
	public byte byteValue()
	{
		return value;
	}

	@Override
	public short shortValue()
	{
		return (short) value;
	}

	@Override
	public int intValue()
	{
		return (int) value;
	}

	@Override
	public long longValue()
	{
		return (long) value;
	}

	@Override
	public float floatValue()
	{
		return (float) value;
	}

	@Override
	public double doubleValue()
	{
		return (double) value;
	}

	public static Byte valueOf(byte value)
	{
		if (cache == null)
			cache = new Byte[256];

		int index = value + 128;

		if (cache[index] == null)
			cache[index] = new Byte(value);

		return cache[index];
	}

	public static Byte valueOf(String value)
	{
		return valueOf(parseByte(value));
	}

	public static Byte valueOf(String value, int radix)
	{
		return valueOf(parseByte(value, radix));
	}

	public static byte parseByte(String value)
	{
		return parseByte(value, 10);
	}

	public static byte parseByte(String value, int radix)
	{
		int result = Integer.parseInt(value, radix);

		if (result < MIN_VALUE || result > MAX_VALUE)
			throw new NumberFormatException(value);

		return (byte) result;
	}

	public static int compare(byte a, byte b)
	{
		return a - b;
	}

	@Override
	public int compareTo(Byte other)
	{
		if (other == null)
			throw new NullPointerException("Missing Byte");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Byte && value == ((Byte) other).value;
	}

	public static int hashCode(byte value)
	{
		return value;
	}

	@Override
	public int hashCode()
	{
		return value;
	}

	public static String toString(byte value)
	{
		return String.valueOf(value);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}
}

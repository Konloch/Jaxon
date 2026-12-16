package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class Short extends Number implements Comparable<Short>
{
	public static final short MIN_VALUE = -32768;
	public static final short MAX_VALUE = 32767;
	public static final int SIZE = 16;
	public static final int BYTES = 2;
	private static Short[] cache;
	private final short value;

	public Short(short value)
	{
		this.value = value;
	}

	public Short(String value)
	{
		this.value = parseShort(value);
	}

	@Override
	public byte byteValue()
	{
		return (byte) value;
	}

	@Override
	public short shortValue()
	{
		return value;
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

	public static Short valueOf(short value)
	{
		if (value < -128 || value > 127)
			return new Short(value);

		if (cache == null)
			cache = new Short[256];

		int index = value + 128;

		if (cache[index] == null)
			cache[index] = new Short(value);

		return cache[index];
	}

	public static Short valueOf(String value)
	{
		return valueOf(parseShort(value));
	}

	public static Short valueOf(String value, int radix)
	{
		return valueOf(parseShort(value, radix));
	}

	public static short parseShort(String value)
	{
		return parseShort(value, 10);
	}

	public static short parseShort(String value, int radix)
	{
		int result = Integer.parseInt(value, radix);

		if (result < MIN_VALUE || result > MAX_VALUE)
			throw new NumberFormatException(value);

		return (short) result;
	}

	public static int compare(short a, short b)
	{
		return a - b;
	}

	@Override
	public int compareTo(Short other)
	{
		if (other == null)
			throw new NullPointerException("Missing Short");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Short && value == ((Short) other).value;
	}

	public static int hashCode(short value)
	{
		return value;
	}

	@Override
	public int hashCode()
	{
		return value;
	}

	public static String toString(short value)
	{
		return String.valueOf(value);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}
}

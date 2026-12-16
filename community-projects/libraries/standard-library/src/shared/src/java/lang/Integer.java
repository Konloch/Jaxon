package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class Integer extends Number implements Comparable<Integer>
{
	public static final int MIN_VALUE = 0x80000000;
	public static final int MAX_VALUE = 0x7FFFFFFF;
	public static final int SIZE = 32;
	public static final int BYTES = 4;
	private static Integer[] cache;
	private final int value;

	public Integer(int value)
	{
		this.value = value;
	}

	public Integer(String value)
	{
		this.value = parseInt(value);
	}

	@Override
	public int intValue()
	{
		return value;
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

	public static Integer valueOf(int value)
	{
		if (value < -128 || value > 127)
			return new Integer(value);

		if (cache == null)
			cache = new Integer[256];

		int index = value + 128;
		if (cache[index] == null)
			cache[index] = new Integer(value);

		return cache[index];
	}

	public static Integer valueOf(String value)
	{
		return valueOf(parseInt(value));
	}

	public static Integer valueOf(String value, int radix)
	{
		return valueOf(parseInt(value, radix));
	}

	public static int parseInt(String value)
	{
		return parseInt(value, 10);
	}

	public static int parseInt(String value, int radix)
	{
		long result = Long.parseLong(value, radix);

		if (result < MIN_VALUE || result > MAX_VALUE)
			throw new NumberFormatException(value);

		return (int) result;
	}

	public static int compare(int a, int b)
	{
		return a < b ? -1 : a == b ? 0 : 1;
	}

	@Override
	public int compareTo(Integer other)
	{
		if (other == null)
			throw new NullPointerException("Missing Integer");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Integer && value == ((Integer) other).value;
	}

	public static int hashCode(int value)
	{
		return value;
	}

	@Override
	public int hashCode()
	{
		return value;
	}

	public static String toString(int value)
	{
		return String.valueOf(value);
	}

	public static String toString(int value, int radix)
	{
		return Long.toString(value, radix);
	}

	public static String toHexString(int value)
	{
		return Long.toHexString(value & 0xFFFFFFFFL);
	}

	public static String toOctalString(int value)
	{
		return Long.toOctalString(value & 0xFFFFFFFFL);
	}

	public static String toBinaryString(int value)
	{
		return Long.toBinaryString(value & 0xFFFFFFFFL);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}
}

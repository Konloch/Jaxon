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

	public static int parseUnsignedInt(String value)
	{
		return parseUnsignedInt(value, 10);
	}

	public static int parseUnsignedInt(String value, int radix)
	{
		if (value != null && value.length() > 0 && value.charAt(0) == '-')
			throw new NumberFormatException(value);

		long result = Long.parseLong(value, radix);

		if (result > 0xFFFFFFFFL)
			throw new NumberFormatException(value);

		return (int) result;
	}

	public static long toUnsignedLong(int value)
	{
		return value & 0xFFFFFFFFL;
	}

	public static String toUnsignedString(int value)
	{
		return Long.toString(toUnsignedLong(value));
	}

	public static String toUnsignedString(int value, int radix)
	{
		return Long.toString(toUnsignedLong(value), radix);
	}

	public static int compareUnsigned(int a, int b)
	{
		return compare(a ^ MIN_VALUE, b ^ MIN_VALUE);
	}

	public static int divideUnsigned(int dividend, int divisor)
	{
		return (int) (toUnsignedLong(dividend) / toUnsignedLong(divisor));
	}

	public static int remainderUnsigned(int dividend, int divisor)
	{
		return (int) (toUnsignedLong(dividend) % toUnsignedLong(divisor));
	}

	public static int highestOneBit(int value)
	{
		return value & (MIN_VALUE >>> numberOfLeadingZeros(value));
	}

	public static int lowestOneBit(int value)
	{
		return value & -value;
	}

	public static int numberOfLeadingZeros(int value)
	{
		if (value == 0)
			return SIZE;

		int count = 0;
		if (value >>> 16 == 0)
		{
			value <<= 16;
			count += 16;
		}

		if (value >>> 24 == 0)
		{
			value <<= 8;
			count += 8;
		}

		if (value >>> 28 == 0)
		{
			value <<= 4;
			count += 4;
		}

		if (value >>> 30 == 0)
		{
			value <<= 2;
			count += 2;
		}

		return value < 0 ? count : count + 1;
	}

	public static int numberOfTrailingZeros(int value)
	{
		return bitCount(lowestOneBit(value) - 1);
	}

	public static int bitCount(int value)
	{
		value -= (value >>> 1) & 0x55555555;
		value = (value & 0x33333333) + (value >>> 2 & 0x33333333);
		value = (value + (value >>> 4)) & 0x0F0F0F0F;
		return value * 0x01010101 >>> 24;
	}

	public static int rotateLeft(int value, int distance)
	{
		return value << distance | value >>> -distance;
	}

	public static int rotateRight(int value, int distance)
	{
		return value >>> distance | value << -distance;
	}

	public static int reverse(int value)
	{
		value = (value & 0x55555555) << 1 | value >>> 1 & 0x55555555;
		value = (value & 0x33333333) << 2 | value >>> 2 & 0x33333333;
		value = (value & 0x0F0F0F0F) << 4 | value >>> 4 & 0x0F0F0F0F;
		return reverseBytes(value);
	}

	public static int reverseBytes(int value)
	{
		return value << 24 | value << 8 & 0x00FF0000 | value >>> 8 & 0x0000FF00 | value >>> 24;
	}

	public static int signum(int value)
	{
		return compare(value, 0);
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

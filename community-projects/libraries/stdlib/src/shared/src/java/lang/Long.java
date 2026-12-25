package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class Long extends Number implements Comparable<Long>
{
	public static final long MIN_VALUE = 0x8000000000000000L;
	public static final long MAX_VALUE = 0x7FFFFFFFFFFFFFFFL;
	public static final int SIZE = 64;
	public static final int BYTES = 8;
	private static final String DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz";

	// Each Unicode decimal block has ten consecutive digits. ASCII and fullwidth digits are handled directly.
	private static final int[] DECIMAL_ZEROS = {
			0x0660, 0x06F0, 0x07C0, 0x0966, 0x09E6, 0x0A66, 0x0AE6, 0x0B66, 0x0BE6,
			0x0C66, 0x0CE6, 0x0D66, 0x0DE6, 0x0E50, 0x0ED0, 0x0F20, 0x1040, 0x1090,
			0x17E0, 0x1810, 0x1946, 0x19D0, 0x1A80, 0x1A90, 0x1B50, 0x1BB0, 0x1C40,
			0x1C50, 0xA620, 0xA8D0, 0xA900, 0xA9D0, 0xA9F0, 0xAA50, 0xABF0
	};

	private static Long[] cache;
	private final long value;

	public Long(long value)
	{
		this.value = value;
	}

	public Long(String value)
	{
		this.value = parseLong(value);
	}

	@Override
	public int intValue()
	{
		return (int) value;
	}

	@Override
	public long longValue()
	{
		return value;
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

	public static Long valueOf(long value)
	{
		if (value < -128 || value > 127)
			return new Long(value);

		if (cache == null)
			cache = new Long[256];

		int index = (int) value + 128;
		if (cache[index] == null)
			cache[index] = new Long(value);

		return cache[index];
	}

	public static Long valueOf(String value)
	{
		return valueOf(parseLong(value));
	}

	public static Long valueOf(String value, int radix)
	{
		return valueOf(parseLong(value, radix));
	}

	public static long parseLong(String value)
	{
		return parseLong(value, 10);
	}

	public static long parseLong(String value, int radix)
	{
		if (value == null || value.length() == 0 || radix < 2 || radix > 36)
			throw new NumberFormatException(value);

		char first = value.charAt(0);
		boolean negative = first == '-';
		int start = negative || first == '+' ? 1 : 0;
		int end = value.length();

		if (start == end)
			throw new NumberFormatException(value);

		if (radix == 10 && end - start <= 18)
		{
			long decimal = parseDecimal(value, start, end);
			return negative ? -decimal : decimal;
		}

		// Accumulate negative values so MIN_VALUE stays in range.
		long limit = negative ? MIN_VALUE : -MAX_VALUE;
		long threshold = limit / radix;
		long result = 0;
		for (int i = start; i < end; i++)
		{
			int digit = parseDigit(value.charAt(i));

			if (digit < 0 || digit >= radix || result < threshold)
				throw new NumberFormatException(value);

			result *= radix;

			if (result < limit + digit)
				throw new NumberFormatException(value);

			result -= digit;
		}

		return negative ? result : -result;
	}

	private static long parseDecimal(String value, int start, int end)
	{
		// Nine decimal digits always fit in an int and two such groups fit in a long.
		if (end - start <= 9)
			return parseDecimalGroup(value, start, end);

		return parseDecimalGroup(value, start, end - 9) * 1000000000L + parseDecimalGroup(value, end - 9, end);
	}

	private static int parseDecimalGroup(String value, int start, int end)
	{
		int result = 0;
		for (int i = start; i < end; i++)
		{
			char c = value.charAt(i);
			int digit = c - '0';

			if (digit < 0 || digit > 9)
			{
				digit = parseDigit(c);

				if (digit < 0 || digit > 9)
					throw new NumberFormatException(value);
			}

			result = result * 10 + digit;
		}

		return result;
	}

	private static int parseDigit(int c)
	{
		if (c >= 0xFF10 && c <= 0xFF5A)
			c -= 0xFEE0;

		if (c >= '0' && c <= '9')
			return c - '0';

		if (c >= 'a' && c <= 'z')
			return c - 'a' + 10;

		if (c >= 'A' && c <= 'Z')
			return c - 'A' + 10;

		int start = 0, end = DECIMAL_ZEROS.length;
		while (start < end)
		{
			int middle = (start + end) >>> 1;
			int digit = c - DECIMAL_ZEROS[middle];

			if (digit < 0)
				end = middle;
			else if (digit > 9)
				start = middle + 1;
			else
				return digit;
		}

		return -1;
	}

	public static long parseUnsignedLong(String value)
	{
		return parseUnsignedLong(value, 10);
	}

	public static long parseUnsignedLong(String value, int radix)
	{
		if (value == null || value.length() == 0 || radix < 2 || radix > 36)
			throw new NumberFormatException(value);

		int start = value.charAt(0) == '+' ? 1 : 0;
		int end = value.length();

		if (start == end)
			throw new NumberFormatException(value);

		if (radix == 10 && end - start <= 18)
			return parseDecimal(value, start, end);

		long threshold = divideUnsigned(-1L, radix);
		int lastDigit = (int) (-1L - threshold * radix);
		long result = 0;
		for (int i = start; i < end; i++)
		{
			int digit = parseDigit(value.charAt(i));

			if (digit < 0 || digit >= radix || compareUnsigned(result, threshold) > 0 || result == threshold && digit > lastDigit)
				throw new NumberFormatException(value);

			result = result * radix + digit;
		}

		return result;
	}

	public static int compareUnsigned(long a, long b)
	{
		return compare(a ^ MIN_VALUE, b ^ MIN_VALUE);
	}

	public static long divideUnsigned(long dividend, long divisor)
	{
		if (divisor < 0)
			return compareUnsigned(dividend, divisor) < 0 ? 0L : 1L;

		if (dividend >= 0)
			return dividend / divisor;

		// Dividing half the dividend leaves at most one extra divisor in the remainder.
		long quotient = ((dividend >>> 1) / divisor) << 1;
		long remainder = dividend - quotient * divisor;
		return compareUnsigned(remainder, divisor) < 0 ? quotient : quotient + 1;
	}

	public static long remainderUnsigned(long dividend, long divisor)
	{
		if (dividend >= 0 && divisor > 0)
			return dividend % divisor;

		return dividend - divideUnsigned(dividend, divisor) * divisor;
	}

	public static long highestOneBit(long value)
	{
		return value & (MIN_VALUE >>> numberOfLeadingZeros(value));
	}

	public static long lowestOneBit(long value)
	{
		return value & -value;
	}

	public static int numberOfLeadingZeros(long value)
	{
		int high = (int) (value >>> 32);
		return high == 0 ? 32 + Integer.numberOfLeadingZeros((int) value) : Integer.numberOfLeadingZeros(high);
	}

	public static int numberOfTrailingZeros(long value)
	{
		int low = (int) value;
		return low == 0 ? 32 + Integer.numberOfTrailingZeros((int) (value >>> 32)) : Integer.numberOfTrailingZeros(low);
	}

	public static int bitCount(long value)
	{
		value -= (value >>> 1) & 0x5555555555555555L;
		value = (value & 0x3333333333333333L) + (value >>> 2 & 0x3333333333333333L);
		value = (value + (value >>> 4)) & 0x0F0F0F0F0F0F0F0FL;
		return (int) (value * 0x0101010101010101L >>> 56);
	}

	public static long rotateLeft(long value, int distance)
	{
		return value << distance | value >>> -distance;
	}

	public static long rotateRight(long value, int distance)
	{
		return value >>> distance | value << -distance;
	}

	public static long reverse(long value)
	{
		return (long) Integer.reverse((int) value) << 32 | Integer.toUnsignedLong(Integer.reverse((int) (value >>> 32)));
	}

	public static long reverseBytes(long value)
	{
		return (long) Integer.reverseBytes((int) value) << 32 | Integer.toUnsignedLong(Integer.reverseBytes((int) (value >>> 32)));
	}

	public static int signum(long value)
	{
		return compare(value, 0);
	}

	public static int compare(long a, long b)
	{
		return a < b ? -1 : a == b ? 0 : 1;
	}

	@Override
	public int compareTo(Long other)
	{
		if (other == null)
			throw new NullPointerException("Missing Long");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Long && value == ((Long) other).value;
	}

	public static int hashCode(long value)
	{
		return (int) (value ^ value >>> 32);
	}

	@Override
	public int hashCode()
	{
		return hashCode(value);
	}

	public static String toString(long value)
	{
		return String.valueOf(value);
	}

	public static String toString(long value, int radix)
	{
		if (radix < 2 || radix > 36 || radix == 10)
			return toString(value);

		boolean negative = value < 0;

		if (!negative)
			value = -value;

		char[] digits = new char[65];
		int start = digits.length;
		do
		{
			digits[--start] = DIGITS.charAt((int) -(value % radix));
			value /= radix;
		}
		while (value != 0);

		if (negative)
			digits[--start] = '-';

		return new String(digits, start, digits.length - start);
	}

	public static String toUnsignedString(long value)
	{
		return toUnsignedString(value, 10);
	}

	public static String toUnsignedString(long value, int radix)
	{
		if (radix < 2 || radix > 36)
			radix = 10;

		if (radix == 2)
			return toBinaryString(value);

		if (radix == 8)
			return toOctalString(value);

		if (radix == 16)
			return toHexString(value);

		if (value >= 0)
			return toString(value, radix);

		// Divide half the unsigned value so the dividend fits in a signed long.
		long half = value >>> 1;
		long quotient = (half / radix) << 1;
		int remainder = ((int) (half % radix) << 1) | ((int) value & 1);

		if (remainder >= radix)
		{
			quotient++;
			remainder -= radix;
		}

		return toString(quotient, radix) + DIGITS.charAt(remainder);
	}

	private static String toUnsignedStringShift(long value, int shift)
	{
		char[] digits = new char[64];
		int mask = (1 << shift) - 1;
		int start = digits.length;
		do
		{
			digits[--start] = DIGITS.charAt((int) value & mask);
			value >>>= shift;
		}
		while (value != 0);

		return new String(digits, start, digits.length - start);
	}

	public static String toHexString(long value)
	{
		return toUnsignedStringShift(value, 4);
	}

	public static String toOctalString(long value)
	{
		return toUnsignedStringShift(value, 3);
	}

	public static String toBinaryString(long value)
	{
		return toUnsignedStringShift(value, 1);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}
}

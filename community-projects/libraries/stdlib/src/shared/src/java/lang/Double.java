package java.lang;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Double extends Number implements Comparable<Double>
{
	private final double value;

	public Double(double value)
	{
		this.value = value;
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
		return value;
	}

	public static Double valueOf(double value)
	{
		return new Double(value);
	}

	@Override
	public int compareTo(Double other)
	{
		if (other == null)
			throw new NullPointerException("Missing Double");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Double && doubleToLongBits(value) == doubleToLongBits(((Double) other).value);
	}

	public static int hashCode(double value)
	{
		return Long.hashCode(doubleToLongBits(value));
	}

	@Override
	public int hashCode()
	{
		return hashCode(value);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}

	public static String toString(double value)
	{
		return FloatingDecimal.toString(value);
	}

	public static int compare(double a, double b)
	{
		if (a < b)
			return -1;

		if (a > b)
			return 1;

		return Long.compare(doubleToLongBits(a), doubleToLongBits(b));
	}

	public static long doubleToLongBits(double value)
	{
		long bits = doubleToRawLongBits(value);
		return (bits & Long.MAX_VALUE) > 0x7FF0000000000000L ? 0x7FF8000000000000L : bits;
	}

	public static long doubleToRawLongBits(double value)
	{
		return MAGIC.rMem64(MAGIC.addr(value));
	}

	public static double longBitsToDouble(long bits)
	{
		double value = 0;
		MAGIC.wMem64(MAGIC.addr(value), bits);

		return value;
	}
}

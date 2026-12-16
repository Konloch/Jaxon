package java.lang;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Double
{
	public static String toString(double value)
	{
		return FloatingDecimal.toString(value);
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

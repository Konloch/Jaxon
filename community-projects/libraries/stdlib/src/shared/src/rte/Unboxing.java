package rte;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class Unboxing
{
	public static byte byteValue(Byte value)
	{
		if (value == null)
			throw new NullPointerException("Missing Byte");

		return value.byteValue();
	}

	public static short shortValue(Short value)
	{
		if (value == null)
			throw new NullPointerException("Missing Short");

		return value.shortValue();
	}

	public static char charValue(Character value)
	{
		if (value == null)
			throw new NullPointerException("Missing Character");

		return value.charValue();
	}

	public static int intValue(Integer value)
	{
		if (value == null)
			throw new NullPointerException("Missing Integer");

		return value.intValue();
	}

	public static long longValue(Long value)
	{
		if (value == null)
			throw new NullPointerException("Missing Long");

		return value.longValue();
	}

	public static float floatValue(Float value)
	{
		if (value == null)
			throw new NullPointerException("Missing Float");

		return value.floatValue();
	}

	public static double doubleValue(Double value)
	{
		if (value == null)
			throw new NullPointerException("Missing Double");

		return value.doubleValue();
	}

	public static boolean booleanValue(Boolean value)
	{
		if (value == null)
			throw new NullPointerException("Missing Boolean");

		return value.booleanValue();
	}
}

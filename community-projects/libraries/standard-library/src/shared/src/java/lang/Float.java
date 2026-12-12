package java.lang;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Float
{
	public static String toString(float value)
	{
		return FloatingDecimal.toString(value);
	}

	public static int floatToRawIntBits(float value)
	{
		return MAGIC.rMem32(MAGIC.addr(value));
	}

	public static float intBitsToFloat(int bits)
	{
		float value = 0;
		MAGIC.wMem32(MAGIC.addr(value), bits);

		return value;
	}
}

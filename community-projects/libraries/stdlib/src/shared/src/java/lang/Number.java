package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public abstract class Number
{
	public byte byteValue()
	{
		return (byte) intValue();
	}

	public short shortValue()
	{
		return (short) intValue();
	}

	public abstract int intValue();

	public abstract long longValue();

	public abstract float floatValue();

	public abstract double doubleValue();
}

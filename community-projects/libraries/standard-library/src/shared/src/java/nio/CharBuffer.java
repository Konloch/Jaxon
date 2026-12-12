package java.nio;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class CharBuffer
{
	private final String value;

	private CharBuffer(String value)
	{
		this.value = value;
	}

	public static CharBuffer wrap(String value)
	{
		return new CharBuffer(value);
	}

	public String toString()
	{
		return value;
	}
}

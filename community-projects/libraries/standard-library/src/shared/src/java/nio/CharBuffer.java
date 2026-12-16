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
		if (value == null)
			throw new NullPointerException("Missing buffer string");

		this.value = value;
	}

	public static CharBuffer wrap(String value)
	{
		return new CharBuffer(value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof CharBuffer && value.equals(((CharBuffer) other).value);
	}

	@Override
	public int hashCode()
	{
		int hash = 1;
		for (int i = value.length() - 1; i >= 0; i--)
			hash = 31 * hash + value.charAt(i);

		return hash;
	}

	public String toString()
	{
		return value;
	}
}

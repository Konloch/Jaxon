package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class Boolean implements Comparable<Boolean>
{
	public static final Boolean TRUE = new Boolean(true);
	public static final Boolean FALSE = new Boolean(false);
	private final boolean value;

	public Boolean(boolean value)
	{
		this.value = value;
	}

	public Boolean(String value)
	{
		this.value = parseBoolean(value);
	}

	public boolean booleanValue()
	{
		return value;
	}

	public static Boolean valueOf(boolean value)
	{
		return value ? TRUE : FALSE;
	}

	public static Boolean valueOf(String value)
	{
		return valueOf(parseBoolean(value));
	}

	public static boolean parseBoolean(String value)
	{
		if (value == null || value.length() != 4)
			return false;

		return (value.charAt(0) | 0x20) == 't' && (value.charAt(1) | 0x20) == 'r'
				&& (value.charAt(2) | 0x20) == 'u' && (value.charAt(3) | 0x20) == 'e';
	}

	public static int compare(boolean a, boolean b)
	{
		return a == b ? 0 : a ? 1 : -1;
	}

	@Override
	public int compareTo(Boolean other)
	{
		if (other == null)
			throw new NullPointerException("Missing Boolean");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Boolean && value == ((Boolean) other).value;
	}

	public static int hashCode(boolean value)
	{
		return value ? 1231 : 1237;
	}

	@Override
	public int hashCode()
	{
		return hashCode(value);
	}

	public static String toString(boolean value)
	{
		return String.valueOf(value);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}
}

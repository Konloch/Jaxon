package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class Character implements Comparable<Character>
{
	public static final char MIN_VALUE = 0;
	public static final char MAX_VALUE = 65535;
	public static final int SIZE = 16;
	public static final int BYTES = 2;
	private static Character[] cache;
	private final char value;

	public Character(char value)
	{
		this.value = value;
	}

	public char charValue()
	{
		return value;
	}

	public static Character valueOf(char value)
	{
		if (value > 127)
			return new Character(value);

		if (cache == null)
			cache = new Character[128];

		if (cache[value] == null)
			cache[value] = new Character(value);

		return cache[value];
	}

	public static int compare(char a, char b)
	{
		return a - b;
	}

	@Override
	public int compareTo(Character other)
	{
		if (other == null)
			throw new NullPointerException("Missing Character");

		return compare(value, other.value);
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof Character && value == ((Character) other).value;
	}

	public static int hashCode(char value)
	{
		return value;
	}

	@Override
	public int hashCode()
	{
		return hashCode(value);
	}

	public static String toString(char value)
	{
		return String.valueOf(value);
	}

	@Override
	public String toString()
	{
		return toString(value);
	}
}

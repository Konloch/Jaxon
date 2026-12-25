package java.lang;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class String
{
	private char[] value;
	private int count;

	public int length()
	{
		return count;
	}

	public char charAt(int index)
	{
		return value[index];
	}
}

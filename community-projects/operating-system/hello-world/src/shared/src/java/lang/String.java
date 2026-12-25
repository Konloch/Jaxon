package java.lang;

public class String
{
	private char[] value;
	private int count;
	
	@Inline
	public int length()
	{
		return count;
	}
	
	@Inline
	public char charAt(int i)
	{
		return value[i];
	}
}

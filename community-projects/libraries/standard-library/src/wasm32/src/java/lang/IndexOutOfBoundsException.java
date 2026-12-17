package java.lang;

public class IndexOutOfBoundsException extends RuntimeException
{
	public IndexOutOfBoundsException()
	{
		this((String) null);
	}

	public IndexOutOfBoundsException(String message)
	{
		super(message);
	}

	public IndexOutOfBoundsException(StringBuilder message)
	{
		this(message.toString());
	}

	public IndexOutOfBoundsException(int index)
	{
		this("Index out of range: " + index);
	}
}

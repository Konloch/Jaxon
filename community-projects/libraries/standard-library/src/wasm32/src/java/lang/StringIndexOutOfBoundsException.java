package java.lang;

public class StringIndexOutOfBoundsException extends IndexOutOfBoundsException
{
	public StringIndexOutOfBoundsException()
	{
		this((String) null);
	}

	public StringIndexOutOfBoundsException(String message)
	{
		super(message);
	}

	public StringIndexOutOfBoundsException(int index)
	{
		this("String index out of range: " + index);
	}
}

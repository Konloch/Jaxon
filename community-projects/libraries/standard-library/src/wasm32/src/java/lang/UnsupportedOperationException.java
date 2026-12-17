package java.lang;

public class UnsupportedOperationException extends RuntimeException
{
	public UnsupportedOperationException()
	{
		this((String) null);
	}

	public UnsupportedOperationException(String message)
	{
		super(message);
	}

	public UnsupportedOperationException(String message, Throwable cause)
	{
		super(message, cause);
	}
}

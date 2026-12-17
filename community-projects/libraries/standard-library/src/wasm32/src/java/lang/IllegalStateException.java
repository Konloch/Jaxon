package java.lang;

public class IllegalStateException extends RuntimeException
{
	public IllegalStateException()
	{
		this((String) null);
	}

	public IllegalStateException(String message)
	{
		super(message);
	}

	public IllegalStateException(String message, Throwable cause)
	{
		super(message, cause);
	}
}

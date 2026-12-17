package java.lang;

public class RuntimeException extends Exception
{
	public RuntimeException()
	{
		this((String) null);
	}

	public RuntimeException(String message)
	{
		super(message);
	}

	public RuntimeException(StringBuilder message)
	{
		this(message.toString());
	}

	public RuntimeException(String message, Throwable cause)
	{
		super(message, cause);
	}
}

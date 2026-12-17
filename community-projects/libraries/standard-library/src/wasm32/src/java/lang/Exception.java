package java.lang;

public class Exception extends Throwable
{
	public Exception()
	{
		this((String) null);
	}

	public Exception(String message)
	{
		super(message);
	}

	public Exception(StringBuilder message)
	{
		this(message.toString());
	}

	public Exception(String message, Throwable cause)
	{
		super(message, cause);
	}
}

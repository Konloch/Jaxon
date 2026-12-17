package java.lang;

public class Error extends Throwable
{
	public Error()
	{
		this((String) null);
	}

	public Error(String message)
	{
		super(message);
	}

	public Error(StringBuilder message)
	{
		this(message.toString());
	}

	public Error(String message, Throwable cause)
	{
		super(message, cause);
	}
}

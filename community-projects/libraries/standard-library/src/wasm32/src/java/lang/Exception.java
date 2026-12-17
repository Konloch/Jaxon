package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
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

	public Exception(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.Exception";
	}
}

package java.lang;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public class Exception extends Throwable
{
	public Exception()
	{
		this((String) null);
	}

	public Exception(String detailMessage)
	{
		super(detailMessage);
	}
	
	public Exception(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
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

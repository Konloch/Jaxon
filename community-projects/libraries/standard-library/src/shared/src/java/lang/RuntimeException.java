package java.lang;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public class RuntimeException extends Exception
{
	public RuntimeException()
	{
		this((String) null);
	}

	public RuntimeException(String detailMessage)
	{
		super(detailMessage);
	}
	
	public RuntimeException(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}

	public RuntimeException(String message, Throwable cause)
	{
		super(message, cause);
	}

	public RuntimeException(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.RuntimeException";
	}
}

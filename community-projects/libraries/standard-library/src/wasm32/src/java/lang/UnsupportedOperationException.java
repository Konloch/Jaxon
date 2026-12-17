package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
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

	@Override
	protected String exceptionName()
	{
		return "java.lang.UnsupportedOperationException";
	}
}

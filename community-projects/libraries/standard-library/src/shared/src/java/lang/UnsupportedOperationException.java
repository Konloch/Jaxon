package java.lang;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class UnsupportedOperationException extends RuntimeException
{
	public UnsupportedOperationException()
	{
		super();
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

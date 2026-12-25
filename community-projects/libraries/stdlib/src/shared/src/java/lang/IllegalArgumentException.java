package java.lang;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class IllegalArgumentException extends RuntimeException
{
	public IllegalArgumentException()
	{
		this((String) null);
	}

	public IllegalArgumentException(String message)
	{
		super(message);
	}

	public IllegalArgumentException(String message, Throwable cause)
	{
		super(message, cause);
	}

	public IllegalArgumentException(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.IllegalArgumentException";
	}
}

package java.lang;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class IllegalStateException extends RuntimeException
{
	public IllegalStateException()
	{
		super();
	}

	public IllegalStateException(String message)
	{
		super(message);
	}

	public IllegalStateException(String message, Throwable cause)
	{
		super(message, cause);
	}

	public IllegalStateException(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.IllegalStateException";
	}
}

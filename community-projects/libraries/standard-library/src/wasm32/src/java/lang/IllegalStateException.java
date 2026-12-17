package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class IllegalStateException extends RuntimeException
{
	public IllegalStateException()
	{
		this((String) null);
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

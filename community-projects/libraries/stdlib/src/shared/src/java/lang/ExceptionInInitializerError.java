package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ExceptionInInitializerError extends LinkageError
{
	public ExceptionInInitializerError()
	{
		this((Throwable) null);
	}

	public ExceptionInInitializerError(String message)
	{
		super(message, null);
	}

	public ExceptionInInitializerError(Throwable cause)
	{
		super(null, cause);
	}

	public Throwable getException()
	{
		return getCause();
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.ExceptionInInitializerError";
	}
}

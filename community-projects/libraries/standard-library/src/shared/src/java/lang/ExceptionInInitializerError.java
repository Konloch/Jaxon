package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ExceptionInInitializerError extends LinkageError
{
	private final Throwable cause;

	public ExceptionInInitializerError()
	{
		this((Throwable) null);
	}

	public ExceptionInInitializerError(String message)
	{
		super(message);
		cause = null;
	}

	public ExceptionInInitializerError(Throwable cause)
	{
		this.cause = cause;
	}

	public Throwable getException()
	{
		return cause;
	}

	public Throwable getCause()
	{
		return cause;
	}
}

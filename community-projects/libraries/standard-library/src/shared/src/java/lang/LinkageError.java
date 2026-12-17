package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class LinkageError extends Error
{
	public LinkageError()
	{
		this(null);
	}

	public LinkageError(String message)
	{
		super(message);
	}

	public LinkageError(String message, Throwable cause)
	{
		super(message, cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.LinkageError";
	}
}

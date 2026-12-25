package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class NoClassDefFoundError extends LinkageError
{
	public NoClassDefFoundError()
	{
		this(null);
	}

	public NoClassDefFoundError(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.NoClassDefFoundError";
	}
}

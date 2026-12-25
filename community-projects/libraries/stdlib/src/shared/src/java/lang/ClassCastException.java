package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ClassCastException extends RuntimeException
{
	public ClassCastException()
	{
		this(null);
	}

	public ClassCastException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.ClassCastException";
	}
}

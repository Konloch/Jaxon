package java.lang;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class UnsupportedOperationException extends RuntimeException
{
	public UnsupportedOperationException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.UnsupportedOperationException";
	}
}

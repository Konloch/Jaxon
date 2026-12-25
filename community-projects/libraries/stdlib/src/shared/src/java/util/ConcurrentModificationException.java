package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class ConcurrentModificationException extends RuntimeException
{
	public ConcurrentModificationException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.util.ConcurrentModificationException";
	}
}

package java.util;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class NoSuchElementException extends RuntimeException
{
	public NoSuchElementException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.util.NoSuchElementException";
	}
}

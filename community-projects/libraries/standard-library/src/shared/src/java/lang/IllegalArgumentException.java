package java.lang;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class IllegalArgumentException extends RuntimeException
{
	public IllegalArgumentException()
	{
		this(null);
	}

	public IllegalArgumentException(String message)
	{
		super(message);
	}
}

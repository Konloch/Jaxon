package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class NegativeArraySizeException extends RuntimeException
{
	public NegativeArraySizeException()
	{
		this(null);
	}

	public NegativeArraySizeException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.NegativeArraySizeException";
	}
}

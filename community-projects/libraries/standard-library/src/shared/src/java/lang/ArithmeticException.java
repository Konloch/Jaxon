package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ArithmeticException extends RuntimeException
{
	public ArithmeticException()
	{
		this(null);
	}

	public ArithmeticException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.ArithmeticException";
	}
}

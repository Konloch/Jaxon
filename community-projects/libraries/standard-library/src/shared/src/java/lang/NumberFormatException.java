package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class NumberFormatException extends IllegalArgumentException
{
	public NumberFormatException()
	{
		this(null);
	}

	public NumberFormatException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.NumberFormatException";
	}
}

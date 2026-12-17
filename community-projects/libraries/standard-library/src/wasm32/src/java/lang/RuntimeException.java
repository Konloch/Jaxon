package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class RuntimeException extends Exception
{
	public RuntimeException()
	{
		this((String) null);
	}

	public RuntimeException(String message)
	{
		super(message);
	}

	public RuntimeException(StringBuilder message)
	{
		this(message.toString());
	}

	public RuntimeException(String message, Throwable cause)
	{
		super(message, cause);
	}

	public RuntimeException(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.RuntimeException";
	}
}

package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class Error extends Throwable
{
	public Error()
	{
		this((String) null);
	}

	public Error(String message)
	{
		super(message);
	}

	public Error(StringBuilder message)
	{
		this(message.toString());
	}

	public Error(String message, Throwable cause)
	{
		super(message, cause);
	}

	public Error(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.Error";
	}
}

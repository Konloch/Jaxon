package java.lang;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public class Error extends Throwable
{
	public Error()
	{
		super();
	}

	public Error(String detailMessage)
	{
		super(detailMessage);
	}
	
	public Error(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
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

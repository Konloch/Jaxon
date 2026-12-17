package java.lang;

/**
 * @author Konloch
 * @since 7/21/2024
 */
public class NullPointerException extends RuntimeException
{
	public NullPointerException()
	{
		this((String) null);
	}

	public NullPointerException(String detailMessage)
	{
		super(detailMessage);
	}
	
	public NullPointerException(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.NullPointerException";
	}
}

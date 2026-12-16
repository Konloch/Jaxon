package java.lang;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public class RuntimeException extends Exception
{
	public RuntimeException()
	{
		this((String) null);
	}

	public RuntimeException(String detailMessage)
	{
		super(detailMessage);
	}
	
	public RuntimeException(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}
}

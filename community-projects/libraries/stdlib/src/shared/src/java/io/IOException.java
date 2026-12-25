package java.io;

/**
 * @author Konloch
 * @since 7/20/2024
 */
public class IOException extends Exception
{
	public IOException()
	{
		super();
	}

	public IOException(String detailMessage)
	{
		super(detailMessage);
	}
	
	public IOException(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}

	public IOException(String message, Throwable cause)
	{
		super(message, cause);
	}

	public IOException(Throwable cause)
	{
		super(cause);
	}

	@Override
	protected String exceptionName()
	{
		return "java.io.IOException";
	}
}

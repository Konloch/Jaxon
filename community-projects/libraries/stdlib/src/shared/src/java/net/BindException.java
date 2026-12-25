package java.net;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class BindException extends SocketException
{
	public BindException()
	{
		this(null);
	}

	public BindException(String message)
	{
		super(message);
	}
}

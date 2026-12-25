package java.net;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class ConnectException extends SocketException
{
	public ConnectException()
	{
		this(null);
	}

	public ConnectException(String message)
	{
		super(message);
	}
}

package java.net;

import java.io.InterruptedIOException;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class SocketTimeoutException extends InterruptedIOException
{
	public SocketTimeoutException()
	{
		this(null);
	}

	public SocketTimeoutException(String message)
	{
		super(message);
	}
}

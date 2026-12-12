package java.net;

import java.io.IOException;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class SocketException extends IOException
{
	public SocketException()
	{
		this(null);
	}

	public SocketException(String message)
	{
		super(message);
	}
}

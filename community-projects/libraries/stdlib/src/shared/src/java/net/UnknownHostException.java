package java.net;

import java.io.IOException;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class UnknownHostException extends IOException
{
	public UnknownHostException()
	{
		this(null);
	}

	public UnknownHostException(String message)
	{
		super(message);
	}
}

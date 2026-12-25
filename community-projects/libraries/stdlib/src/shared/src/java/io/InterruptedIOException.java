package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class InterruptedIOException extends IOException
{
	public int bytesTransferred;

	public InterruptedIOException()
	{
		this(null);
	}

	public InterruptedIOException(String message)
	{
		super(message);
	}
}

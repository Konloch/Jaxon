package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class EOFException extends IOException
{
	public EOFException()
	{
		this(null);
	}

	public EOFException(String message)
	{
		super(message);
	}
}

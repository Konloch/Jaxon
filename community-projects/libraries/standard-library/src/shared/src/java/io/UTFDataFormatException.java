package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class UTFDataFormatException extends IOException
{
	public UTFDataFormatException()
	{
		this(null);
	}

	public UTFDataFormatException(String message)
	{
		super(message);
	}
}

package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class FileNotFoundException extends IOException
{
	public FileNotFoundException()
	{
		this(null);
	}

	public FileNotFoundException(String message)
	{
		super(message);
	}
}

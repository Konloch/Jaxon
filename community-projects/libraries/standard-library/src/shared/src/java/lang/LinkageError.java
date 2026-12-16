package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class LinkageError extends Error
{
	public LinkageError()
	{
		this(null);
	}

	public LinkageError(String message)
	{
		super(message);
	}
}

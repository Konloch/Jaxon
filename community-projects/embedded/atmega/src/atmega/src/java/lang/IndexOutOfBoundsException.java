package java.lang;

/**
 * @author Konloch
 * @date 12/22/2026
 * @since 7/20/2024
 */
public class IndexOutOfBoundsException extends RuntimeException
{
	public IndexOutOfBoundsException(String detailMessage)
	{
		super(detailMessage);
	}

	public IndexOutOfBoundsException(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}
}

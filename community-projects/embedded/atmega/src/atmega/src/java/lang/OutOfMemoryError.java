package java.lang;

/**
 * @author Konloch
 * @date 12/22/2026
 * @since 7/20/2024
 */
public class OutOfMemoryError extends Error
{
	public OutOfMemoryError(String detailMessage)
	{
		super(detailMessage);
	}

	public OutOfMemoryError(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}
}

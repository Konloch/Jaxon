package java.lang;

/**
 * @author Konloch
 * @date 12/22/2026
 * @since 7/21/2024
 */
public class BufferOverflowException extends RuntimeException
{
	public BufferOverflowException(String detailMessage)
	{
		super(detailMessage);
	}

	public BufferOverflowException(StringBuilder detailMessage)
	{
		this(detailMessage.toString());
	}
}

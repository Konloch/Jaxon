package java.nio;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class BufferOverflowException extends RuntimeException
{
	public BufferOverflowException()
	{
		super("Buffer overflow");
	}
}

package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class OutOfMemoryError extends Error
{
	public OutOfMemoryError()
	{
		this((String) null);
	}

	public OutOfMemoryError(String message)
	{
		super(message);
	}

	public OutOfMemoryError(StringBuilder message)
	{
		this(message.toString());
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.OutOfMemoryError";
	}
}

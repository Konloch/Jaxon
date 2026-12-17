package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class IndexOutOfBoundsException extends RuntimeException
{
	public IndexOutOfBoundsException()
	{
		this((String) null);
	}

	public IndexOutOfBoundsException(String message)
	{
		super(message);
	}

	public IndexOutOfBoundsException(StringBuilder message)
	{
		this(message.toString());
	}

	public IndexOutOfBoundsException(int index)
	{
		this("Index out of range: " + index);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.IndexOutOfBoundsException";
	}
}

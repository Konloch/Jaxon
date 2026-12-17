package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ArrayStoreException extends RuntimeException
{
	public ArrayStoreException()
	{
		this(null);
	}

	public ArrayStoreException(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.ArrayStoreException";
	}
}

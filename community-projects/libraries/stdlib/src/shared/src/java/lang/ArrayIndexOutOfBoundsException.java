package java.lang;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ArrayIndexOutOfBoundsException extends IndexOutOfBoundsException
{
	public ArrayIndexOutOfBoundsException()
	{
		this(null);
	}

	public ArrayIndexOutOfBoundsException(String message)
	{
		super(message);
	}

	public ArrayIndexOutOfBoundsException(int index)
	{
		this("Array index out of range: " + index);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.ArrayIndexOutOfBoundsException";
	}
}

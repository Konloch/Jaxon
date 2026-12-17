package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class StringIndexOutOfBoundsException extends IndexOutOfBoundsException
{
	public StringIndexOutOfBoundsException()
	{
		this((String) null);
	}

	public StringIndexOutOfBoundsException(String message)
	{
		super(message);
	}

	public StringIndexOutOfBoundsException(int index)
	{
		this("String index out of range: " + index);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.StringIndexOutOfBoundsException";
	}
}

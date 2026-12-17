package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class StackOverflowError extends Error
{
	public StackOverflowError()
	{
		this((String) null);
	}

	public StackOverflowError(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.StackOverflowError";
	}
}

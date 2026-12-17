package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class AssertionError extends Error
{
	public AssertionError()
	{
		this((String) null);
	}

	public AssertionError(String message)
	{
		super(message);
	}

	@Override
	protected String exceptionName()
	{
		return "java.lang.AssertionError";
	}
}

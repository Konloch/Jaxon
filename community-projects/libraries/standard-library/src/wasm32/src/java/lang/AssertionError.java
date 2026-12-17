package java.lang;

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
}

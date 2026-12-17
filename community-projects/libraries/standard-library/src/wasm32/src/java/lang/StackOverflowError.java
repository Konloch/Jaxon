package java.lang;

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
}

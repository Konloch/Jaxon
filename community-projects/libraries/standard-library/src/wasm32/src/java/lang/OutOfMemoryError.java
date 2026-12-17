package java.lang;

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
}

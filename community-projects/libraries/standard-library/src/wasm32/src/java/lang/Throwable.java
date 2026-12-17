package java.lang;

public class Throwable
{
	public final String detailMessage;
	private final Throwable cause;

	public Throwable()
	{
		this(null, null);
	}

	public Throwable(String message)
	{
		this(message, null);
	}

	public Throwable(StringBuilder message)
	{
		this(message.toString());
	}

	public Throwable(String message, Throwable cause)
	{
		detailMessage = message;
		this.cause = cause;
	}

	public String getMessage()
	{
		return detailMessage;
	}

	public Throwable getCause()
	{
		return cause;
	}
}

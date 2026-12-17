package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class Throwable
{
	public final String detailMessage;
	private Throwable cause;
	private Throwable[] suppressed;
	private int suppressedCount;

	public Throwable()
	{
		this((String) null);
	}

	public Throwable(String message)
	{
		detailMessage = message;
		cause = this;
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

	public Throwable(Throwable cause)
	{
		this(cause == null ? null : cause.toString(), cause);
	}

	public String getMessage()
	{
		return detailMessage;
	}

	public String getLocalizedMessage()
	{
		return getMessage();
	}

	public Throwable getCause()
	{
		return cause == this ? null : cause;
	}

	public Throwable initCause(Throwable cause)
	{
		if (this.cause != this)
			throw new IllegalStateException("Cause already initialized", this);

		if (cause == this)
			throw new IllegalArgumentException("Self-causation not permitted", this);

		this.cause = cause;
		return this;
	}

	public final void addSuppressed(Throwable exception)
	{
		if (exception == this)
			throw new IllegalArgumentException("Self-suppression not permitted", this);

		if (exception == null)
			throw new NullPointerException("Cannot suppress a null exception");

		if (suppressed == null)
			suppressed = new Throwable[1];
		else if (suppressedCount == suppressed.length)
		{
			Throwable[] expanded = new Throwable[suppressedCount * 2];
			for (int i = 0; i < suppressedCount; i++)
				expanded[i] = suppressed[i];

			suppressed = expanded;
		}

		suppressed[suppressedCount++] = exception;
	}

	public final Throwable[] getSuppressed()
	{
		Throwable[] result = new Throwable[suppressedCount];
		for (int i = 0; i < suppressedCount; i++)
			result[i] = suppressed[i];

		return result;
	}

	protected String exceptionName()
	{
		return "java.lang.Throwable";
	}

	@Override
	public String toString()
	{
		String message = getLocalizedMessage();

		if (message == null)
			return exceptionName();

		return exceptionName() + ": " + message;
	}
}

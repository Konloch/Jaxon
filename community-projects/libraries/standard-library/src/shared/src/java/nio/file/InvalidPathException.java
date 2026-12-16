package java.nio.file;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class InvalidPathException extends IllegalArgumentException
{
	private final String input;
	private final int index;

	public InvalidPathException(String input, String reason)
	{
		this(input, reason, -1);
	}

	public InvalidPathException(String input, String reason, int index)
	{
		super(reason);

		if (input == null || reason == null)
			throw new NullPointerException();

		if (index < -1)
			throw new IllegalArgumentException();

		this.input = input;
		this.index = index;
	}

	public String getInput()
	{
		return input;
	}

	public String getReason()
	{
		return super.getMessage();
	}

	public int getIndex()
	{
		return index;
	}

	@Override
	public String getMessage()
	{
		if (index < 0)
			return getReason() + ": " + input;

		return getReason() + " at index " + index + ": " + input;
	}
}

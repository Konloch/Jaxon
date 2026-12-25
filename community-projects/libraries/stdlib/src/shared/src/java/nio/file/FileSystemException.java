package java.nio.file;

import java.io.IOException;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public class FileSystemException extends IOException
{
	private final String file, other, reason;

	public FileSystemException(String file)
	{
		this(file, null, null);
	}

	public FileSystemException(String file, String other, String reason)
	{
		super(message(file, other, reason));
		this.file = file;
		this.other = other;
		this.reason = reason;
	}

	private static String message(String file, String other, String reason)
	{
		if (file == null && other == null)
			return reason;

		String result = file == null ? "" : file;

		if (other != null)
			result += " -> " + other;

		return reason == null ? result : result + ": " + reason;
	}

	public String getFile()
	{
		return file;
	}

	public String getOtherFile()
	{
		return other;
	}

	public String getReason()
	{
		return reason;
	}

	@Override
	protected String exceptionName()
	{
		return "java.nio.file.FileSystemException";
	}
}

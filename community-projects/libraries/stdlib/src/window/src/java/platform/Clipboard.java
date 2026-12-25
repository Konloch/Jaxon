package java.platform;

/**
 * @author Konloch
 * @date 12/20/2026
 */
public final class Clipboard
{
	private Clipboard()
	{
	}

	/**
	 * Reads text with LF line breaks. Returns -1 if unavailable or the required
	 * length without copying if the destination is too small.
	 */
	public static int read(char[] text, int offset, int length)
	{
		if (text == null || offset < 0 || length < 0 || offset > text.length - length)
			return -1;

		return ClipboardBackend.read(text, offset, length);
	}

	/**
	 * Returns true once the system owns the copied text.
	 */
	public static boolean write(char[] text, int offset, int length)
	{
		if (text == null || offset < 0 || length < 0 || offset > text.length - length)
			return false;

		return ClipboardBackend.write(text, offset, length);
	}
}

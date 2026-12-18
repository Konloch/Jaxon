package n64;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Console
{
	@Link
	private static native void console_init();

	@Link
	private static native void console_close();

	@Link
	private static native int puts(int text);

	public static void init()
	{
		console_init();
	}

	public static void println(String text)
	{
		byte[] bytes = new byte[text.length() + 1];
		for (int i = 0; i < text.length(); i++)
			bytes[i] = (byte) text.charAt(i);

		puts(MAGIC.addr(bytes[0]));
	}

	public static void close()
	{
		console_close();
	}
}

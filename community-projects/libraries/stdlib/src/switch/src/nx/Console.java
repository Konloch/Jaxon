package nx;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Console
{
	@Link
	private static native long consoleInit(long console);

	@Link
	private static native void consoleUpdate(long console);

	@Link
	private static native void consoleExit(long console);

	@Link
	private static native int puts(long text);

	public static void init()
	{
		consoleInit(0);
	}

	public static void println(String text)
	{
		byte[] bytes = new byte[text.length() + 1];
		for (int i = 0; i < text.length(); i++)
			bytes[i] = (byte) text.charAt(i);

		puts(MAGIC.addr(bytes[0]));
	}

	public static void update()
	{
		consoleUpdate(0);
	}

	public static void close()
	{
		consoleExit(0);
	}
}

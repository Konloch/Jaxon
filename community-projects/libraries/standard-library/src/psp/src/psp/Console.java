package psp;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Console
{
	@Link("pspDebugScreenInit")
	public static native void init();

	@Link
	private static native int pspDebugScreenPuts(int text);

	public static void println(String text)
	{
		int length = text.length();
		byte[] bytes = new byte[length + 2];
		for (int i = 0; i < length; i++)
			bytes[i] = (byte) text.charAt(i);

		bytes[length] = (byte) '\n';
		pspDebugScreenPuts(MAGIC.addr(bytes[0]));
	}
}

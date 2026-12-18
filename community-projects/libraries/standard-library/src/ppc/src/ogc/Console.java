package ogc;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Console
{
	@Link
	private static native void CON_Init(int buffer, int x, int y, int width, int height, int stride);

	@Link
	private static native int puts(int text);

	public static void init()
	{
		Video.init();
		CON_Init(Video.getFrontBuffer(), 20, 20, Video.getWidth() - 40, Video.getHeight() - 40, Video.getStride());
	}

	public static void println(String text)
	{
		byte[] bytes = new byte[text.length() + 1];
		for (int i = 0; i < text.length(); i++)
			bytes[i] = (byte) text.charAt(i);

		puts(MAGIC.addr(bytes[0]));
	}
}

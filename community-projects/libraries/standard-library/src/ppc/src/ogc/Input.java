package ogc;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int LEFT = 1, RIGHT = 2, DOWN = 4, UP = 8;
	public static final int Z = 16, A = 256, B = 512, START = 4096;

	@Link
	private static native int PAD_Init();

	@Link
	private static native int PAD_ScanPads();

	@Link
	private static native int PAD_ButtonsHeld(int port);

	@Link
	private static native int PAD_StickX(int port);

	public static void init()
	{
		PAD_Init();
		Remote.init();
	}

	public static int read()
	{
		PAD_ScanPads();
		int keys = PAD_ButtonsHeld(0) | Remote.read();
		int x = (byte) PAD_StickX(0);

		if (x < -24)
			keys |= LEFT;
		else if (x > 24)
			keys |= RIGHT;

		return keys;
	}

	public static void close()
	{
		Remote.close();
	}
}

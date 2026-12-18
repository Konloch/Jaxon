package psp;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int SELECT = 1, START = 8, UP = 16, RIGHT = 32, DOWN = 64, LEFT = 128;
	public static final int TRIANGLE = 0x1000, CIRCLE = 0x2000, CROSS = 0x4000, SQUARE = 0x8000;
	private static final int[] pad = new int[4];

	@Link
	private static native int sceCtrlSetSamplingCycle(int cycle);

	@Link
	private static native int sceCtrlSetSamplingMode(int mode);

	@Link
	private static native int sceCtrlPeekBufferPositive(int data, int count);

	public static void init()
	{
		sceCtrlSetSamplingCycle(0);
		sceCtrlSetSamplingMode(1);
	}

	public static int readKeys()
	{
		if (sceCtrlPeekBufferPositive(MAGIC.addr(pad[0]), 1) <= 0)
			return 0;

		// SceCtrlData begins with a timestamp, the button mask and the two stick axes.
		int keys = pad[1], x = pad[2] & 255, y = pad[2] >> 8 & 255;

		if (x < 64)
			keys |= LEFT;
		else if (x >= 192)
			keys |= RIGHT;

		if (y < 64)
			keys |= UP;
		else if (y >= 192)
			keys |= DOWN;

		return keys;
	}
}

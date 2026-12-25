package vita;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int SELECT = 1, START = 8, UP = 16, RIGHT = 32, DOWN = 64, LEFT = 128;
	public static final int CIRCLE = 0x2000, CROSS = 0x4000, INTERCEPTED = 0x10000;

	// SceCtrlData and SceTouchData each begin with a 64-bit timestamp.
	private static final int[] pad = new int[8];
	private static final int[] touch = new int[36];

	@Link
	private static native int sceCtrlPeekBufferPositive(int port, int data, int count);

	@Link
	private static native int sceTouchSetSamplingState(int port, int state);

	@Link
	private static native int sceTouchPeek(int port, int data, int count);

	public static int held()
	{
		return sceCtrlPeekBufferPositive(0, MAGIC.addr(pad[0]), 1) > 0 ? pad[2] : 0;
	}

	public static void sampleTouch(boolean enabled)
	{
		sceTouchSetSamplingState(0, enabled ? 1 : 0);
	}

	public static boolean readTouch()
	{
		return sceTouchPeek(0, MAGIC.addr(touch[0]), 1) > 0 && touch[3] > 0;
	}

	// The first front-panel contact stores X and Y at offsets 18 and 20,
	// in units of half a display pixel.
	public static int touchX()
	{
		return touch[4] >>> 17;
	}

	public static int touchY()
	{
		return (touch[5] & 0xFFFF) >> 1;
	}
}

package ctr;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int A = 1, B = 2, SELECT = 4, START = 8, TOUCH = 1 << 20;
	public static final int RIGHT = 16 | 1 << 28, LEFT = 32 | 1 << 29;
	public static final int UP = 64 | 1 << 30, DOWN = 128 | 1 << 31;
	private static final int[] touch = new int[1];

	@Link
	public static native boolean aptMainLoop();

	@Link
	public static native boolean aptIsActive();

	@Link
	public static native void hidScanInput();

	@Link
	public static native int hidKeysHeld();

	@Link
	private static native void hidTouchRead(int address);

	// libctru stores calibrated X and Y in consecutive unsigned halfwords.
	public static void readTouch()
	{
		hidTouchRead(MAGIC.addr(touch[0]));
	}

	public static int touchX()
	{
		return touch[0] & 0xFFFF;
	}

	public static int touchY()
	{
		return touch[0] >>> 16;
	}
}

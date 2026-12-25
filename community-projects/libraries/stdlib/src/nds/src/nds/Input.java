package nds;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Input
{
	public static final int A = 1, B = 2, SELECT = 4, START = 8;
	public static final int RIGHT = 16, LEFT = 32, UP = 64, DOWN = 128;
	public static final int R = 256, L = 512, X = 1024, Y = 2048, LID = 4096, TOUCH = 16384;
	private static final int[] touch = new int[2];

	@Link
	public static native void scanKeys();

	@Link
	public static native int keysHeld();

	@Link
	public static native int keysDown();

	@Link
	private static native boolean touchRead(int address);

	// Calico writes four halfwords. The first word holds calibrated X and Y.
	public static boolean readTouch()
	{
		return touchRead(MAGIC.addr(touch[0]));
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

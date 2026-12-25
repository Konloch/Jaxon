package ps1;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int SELECT = 1, START = 8, UP = 16, RIGHT = 32, DOWN = 64, LEFT = 128;
	public static final int CIRCLE = 1 << 13, CROSS = 1 << 14;
	private static final int[] first = new int[9], second = new int[9];

	@Link
	private static native void InitPAD(int first, int firstLength, int second, int secondLength);

	@Link
	private static native void StartPAD();

	@Link
	private static native void ChangeClearPAD(int mode);

	@Link
	private static native void StopPAD();

	public static void init()
	{
		// The BIOS writes a 34-byte response for each controller port at VBlank.
		first[0] = -1;
		second[0] = -1;
		InitPAD(MAGIC.addr(first[0]), 34, MAGIC.addr(second[0]), 34);
		StartPAD();
		ChangeClearPAD(0);
	}

	public static void close()
	{
		StopPAD();
	}

	public static int held()
	{
		int state = first[0];
		if ((state & 255) != 0)
			return 0;

		// Digital pads, analog joysticks and DualShock pads use active-low buttons.
		int type = state >> 12 & 15;
		if (type != 4 && type != 5 && type != 7)
			return 0;

		return ~state >>> 16;
	}
}

package wiiu;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class GamePad
{
	public static final int A = 0x8000, B = 0x4000, PLUS = 8, MINUS = 4;
	public static final int LEFT = 0x40000800, RIGHT = 0x20000400, UP = 0x10000200, DOWN = 0x08000100;
	public static final int WIDTH = 854, HEIGHT = 480;
	private static final int TP_NORMAL = 0x52, TP_854_480 = 2;
	private static final int[] status = new int[0xAC / 4];
	private static final int[] point = new int[2];
	private static final int[] error = new int[1];
	private static boolean touching;
	private static int keys;

	@Link
	private static native int VPADRead(int channel, int status, int count, int error);

	@Link
	private static native void VPADGetTPCalibratedPointEx(int channel, int resolution, int dest, int source);

	public static int read()
	{
		int address = MAGIC.addr(status[0]);
		if (VPADRead(0, address, 1, MAGIC.addr(error[0])) <= 0)
		{
			// Preserve the previous state between samples and while the channel is busy.
			if (error[0] != -1 && error[0] != -4)
			{
				keys = 0;
				touching = false;
			}

			return keys;
		}

		keys = status[0];
		int touch = address + TP_NORMAL;
		touching = MAGIC.rMem16(touch + 4) != 0 && MAGIC.rMem16(touch + 6) == 0;

		if (touching)
			VPADGetTPCalibratedPointEx(0, TP_854_480, MAGIC.addr(point[0]), touch);

		return keys;
	}

	public static boolean isTouched()
	{
		return touching;
	}

	public static int getX()
	{
		return Math.min(point[0] >>> 16, WIDTH - 1);
	}

	public static int getY()
	{
		return Math.min(point[0] & 0xFFFF, HEIGHT - 1);
	}
}

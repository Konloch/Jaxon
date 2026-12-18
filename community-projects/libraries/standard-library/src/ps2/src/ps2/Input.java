package ps2;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int SELECT = 1, START = 8, UP = 16, RIGHT = 32, DOWN = 64, LEFT = 128;
	public static final int CIRCLE = 0x2000, CROSS = 0x4000;
	private static final int STABLE = 6, FINDCTP1 = 2;

	// libpad writes two status blocks to a 64-byte aligned 256-byte area.
	private static final byte[] area = new byte[256 + 63];
	private static final int[] buttons = new int[8];
	private static boolean initialized, opened;

	@Link
	private static native void sceSifInitRpc(int mode);

	@Link
	private static native int SifLoadModule(int path, int length, int args);

	@Link
	private static native int padInit(int mode);

	@Link
	private static native int padPortOpen(int port, int slot, int area);

	@Link
	private static native int padPortClose(int port, int slot);

	@Link
	private static native int padGetState(int port, int slot);

	@Link
	private static native int padRead(int port, int slot, int data);

	private static int load(String name)
	{
		byte[] path = new byte[name.length() + 1];
		for (int i = 0; i < name.length(); i++)
			path[i] = (byte) name.charAt(i);

		return SifLoadModule(MAGIC.addr(path[0]), 0, 0);
	}

	public static void init()
	{
		if (!initialized)
		{
			sceSifInitRpc(0);
			load("rom0:SIO2MAN");

			if (load("rom0:PADMAN") < 0 || padInit(0) < 0)
				return;

			initialized = true;
		}

		if (!opened)
			opened = padPortOpen(0, 0, (MAGIC.addr(area[0]) + 63) & ~63) != 0;
	}

	public static int held()
	{
		if (!opened)
			return 0;

		int state = padGetState(0, 0);
		if (state != STABLE && state != FINDCTP1)
			return 0;

		// padButtonStatus begins with two status bytes followed by active-low buttons.
		if (padRead(0, 0, MAGIC.addr(buttons[0])) == 0)
			return 0;

		return ~buttons[0] >>> 16;
	}

	public static void close()
	{
		if (opened)
			padPortClose(0, 0);

		opened = false;
	}
}

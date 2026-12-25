package n64;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int A = 0x8000, B = 0x4000, Z = 0x2000, START = 0x1000;
	public static final int UP = 0x0800, DOWN = 0x0400, LEFT = 0x0200, RIGHT = 0x0100;
	private static final int[] pad = new int[2];
	private static int keys, previous;

	@Link
	private static native void joypad_init();

	@Link
	private static native void joypad_close();

	@Link
	private static native void joypad_poll();

	// The o64 ABI passes the address of the returned joypad_inputs_t before the port.
	@Link
	private static native void joypad_get_inputs(int inputs, int port);

	public static void init()
	{
		joypad_init();
		keys = previous = 0;
	}

	public static void close()
	{
		joypad_close();
	}

	public static void update()
	{
		joypad_poll();
		joypad_get_inputs(MAGIC.addr(pad[0]), 0);

		previous = keys;
		keys = pad[0] >>> 16;
		int x = (byte) (pad[0] >> 8), y = (byte) pad[0];

		if (x < -32)
			keys |= LEFT;
		else if (x > 32)
			keys |= RIGHT;

		if (y < -32)
			keys |= DOWN;
		else if (y > 32)
			keys |= UP;
	}

	public static int held()
	{
		return keys;
	}

	public static int pressed()
	{
		return keys & ~previous;
	}

	public static int released()
	{
		return previous & ~keys;
	}
}

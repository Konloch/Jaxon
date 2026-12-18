package ogc;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Remote
{
	private static final int B = 4, A = 8, HOME = 128, PLUS = 4096;
	private static boolean ready;

	@Link
	private static native int WPAD_Init();

	@Link
	private static native int WPAD_ScanPads();

	@Link
	private static native int WPAD_ButtonsHeld(int channel);

	@Link
	private static native int WPAD_Shutdown();

	static void init()
	{
		ready = WPAD_Init() >= 0;
	}

	static int read()
	{
		if (!ready)
			return 0;

		WPAD_ScanPads();
		int buttons = WPAD_ButtonsHeld(0);

		// The Wii Remote D-pad occupies bits 8 to 11 in the same order as PAD.
		int keys = buttons >> 8 & 15;
		if ((buttons & A) != 0)
			keys |= Input.A;

		if ((buttons & B) != 0)
			keys |= Input.B;

		if ((buttons & PLUS) != 0)
			keys |= Input.START;

		if ((buttons & HOME) != 0)
			keys |= Input.Z;

		return keys;
	}

	static void close()
	{
		if (ready)
			WPAD_Shutdown();

		ready = false;
	}
}

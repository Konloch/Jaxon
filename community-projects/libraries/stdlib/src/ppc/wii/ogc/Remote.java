package ogc;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Remote
{
	static final boolean HAS_POINTER = true;

	private static final int B = 4, A = 8, HOME = 128, PLUS = 4096;
	private static boolean ready, pointer;
	private static boolean pointing, held, clicking;

	@Link
	private static native int WPAD_SetDataFormat(int channel, int format);

	@Link
	private static native int WPAD_SetVRes(int channel, int width, int height);

	@Link
	private static native int WPAD_Data(int channel);

	@Link
	private static native int WPAD_Init();

	@Link
	private static native int WPAD_ScanPads();

	@Link
	private static native int WPAD_ButtonsHeld(int channel);

	@Link
	private static native int WPAD_Shutdown();

	static void init(boolean enablePointer)
	{
		ready = WPAD_Init() >= 0;
		pointer = enablePointer;
		pointing = held = clicking = false;
		Input.x = Input.y = -1;

		if (!ready || !pointer)
			return;

		WPAD_SetDataFormat(0, 2); //WPAD_FMT_BTNS_ACC_IR
		WPAD_SetVRes(0, Video.getWidth(), Video.getHeight());
	}

	// libogc returns bounded IR coordinates as positive IEEE 754 floats.
	private static int coordinate(int bits)
	{
		int exponent = (bits >>> 23) - 127;
		if (exponent < 0 || exponent > 22)
			return 0;

		return ((bits & 0x7FFFFF) | 0x800000) >>> (23 - exponent);
	}

	static int read()
	{
		if (!ready)
			return 0;

		WPAD_ScanPads();
		int buttons = WPAD_ButtonsHeld(0);

		// The Wii Remote D-pad occupies bits 8 to 11 in the same order as PAD.
		int keys = buttons >> 8 & 15;
		boolean pressed = (buttons & A) != 0;

		if (pointer)
		{
			// WPADData.ir starts at byte 28. ir_t.valid, x and y start at byte 144.
			int data = WPAD_Data(0);
			boolean valid = data != 0 && MAGIC.rMem32(data + 172) != 0;

			if (valid)
			{
				int x = coordinate(MAGIC.rMem32(data + 176));
				int y = coordinate(MAGIC.rMem32(data + 180));

				if (Input.x != x || Input.y != y)
					pointing = true;

				Input.x = x;
				Input.y = y;
				keys |= Input.POINTER;
			}

			if ((keys & 15) != 0)
				pointing = false;

			// Keep a press on its original route until release, even if IR drops out.
			if (pressed && !held)
				clicking = valid && pointing;

			held = pressed;
		}

		if (pressed)
			keys |= pointer && clicking ? Input.CLICK : Input.A;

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

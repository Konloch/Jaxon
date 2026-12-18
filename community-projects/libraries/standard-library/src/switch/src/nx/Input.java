package nx;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Input
{
	public static final int A = 1, B = 2, PLUS = 1 << 10;
	public static final int LEFT = 0x111000, UP = 0x222000, RIGHT = 0x444000, DOWN = 0x888000;

	// PadState stores buttons_cur and buttons_old at byte offsets 16 and 24.
	private static final long[] pad = new long[7];
	private static final long[] touch = new long[82];

	@Link
	public static native boolean appletMainLoop();

	@Link
	public static native int appletGetFocusState();

	@Link
	private static native void padConfigureInput(int players, int styles);

	@Link
	private static native void padInitializeWithMask(long state, long mask);

	@Link
	private static native void padUpdate(long state);

	@Link
	public static native void hidInitializeTouchScreen();

	@Link
	private static native long hidGetTouchScreenStates(long states, long count);

	public static void init()
	{
		// All standard controller styles, player one and the handheld controller.
		padConfigureInput(1, 31);
		padInitializeWithMask(MAGIC.addr(pad[0]), 0x100000001L);
	}

	public static void update()
	{
		padUpdate(MAGIC.addr(pad[0]));
	}

	public static long held()
	{
		return pad[2];
	}

	public static long pressed()
	{
		return pad[2] & ~pad[3];
	}

	public static boolean readTouch()
	{
		// HidTouchScreenState contains a 16-byte header followed by 16 40-byte contacts.
		return hidGetTouchScreenStates(MAGIC.addr(touch[0]), 1) != 0 && (int) touch[1] > 0;
	}

	public static int touchX()
	{
		return (int) touch[4];
	}

	public static int touchY()
	{
		return (int) (touch[4] >>> 32);
	}
}

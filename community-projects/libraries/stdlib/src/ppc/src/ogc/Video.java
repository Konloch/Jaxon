package ogc;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Video
{
	private static int mode, front, back, width, height, stride;

	@Link
	private static native void VIDEO_Init();

	@Link
	private static native int VIDEO_GetPreferredMode(int mode);

	@Link
	private static native int SYS_AllocateFramebuffer(int mode);

	@Link
	private static native void VIDEO_Configure(int mode);

	@Link
	private static native void VIDEO_ClearFrameBuffer(int mode, int buffer, int color);

	@Link
	private static native void VIDEO_SetNextFramebuffer(int buffer);

	@Link
	private static native void VIDEO_SetBlack(boolean black);

	@Link
	private static native void VIDEO_Flush();

	@Link("VIDEO_WaitVSync")
	public static native void waitForVBlank();

	private static int allocate()
	{
		int address = SYS_AllocateFramebuffer(mode);
		if (address == 0)
			rte.DynamicRuntime.rtError();

		// MEM_K0_TO_K1 gives the uncached alias used by the video interface.
		int buffer = address | 0x40000000;
		VIDEO_ClearFrameBuffer(mode, buffer, 0x10801080);
		return buffer;
	}

	public static void init()
	{
		if (mode == 0)
		{
			VIDEO_Init();
			mode = VIDEO_GetPreferredMode(0);
			if (mode == 0)
				rte.DynamicRuntime.rtError();

			// GXRModeObj starts with viTVMode, fbWidth, efbHeight and xfbHeight.
			width = MAGIC.rMem16(mode + 4) & 0xFFFF;
			height = MAGIC.rMem16(mode + 8) & 0xFFFF;
			stride = ((width + 15) & -16) * 2;

			if (width == 0 || (width & 1) != 0 || height == 0)
				rte.DynamicRuntime.rtError();

			front = allocate();
			VIDEO_Configure(mode);
		}

		VIDEO_SetNextFramebuffer(front);
		VIDEO_SetBlack(false);
		VIDEO_Flush();
		waitForVBlank();

		if ((MAGIC.rMem32(mode) & 1) != 0)
			waitForVBlank();
	}

	public static int getWidth()
	{
		return width;
	}

	public static int getHeight()
	{
		return height;
	}

	public static int getStride()
	{
		return stride;
	}

	public static int getFrontBuffer()
	{
		return front;
	}

	public static int getBackBuffer()
	{
		if (back == 0)
			back = allocate();

		return back;
	}

	public static void swap()
	{
		int previous = front;
		front = getBackBuffer();
		back = previous;
		VIDEO_SetNextFramebuffer(front);
		VIDEO_Flush();
		waitForVBlank();
	}
}

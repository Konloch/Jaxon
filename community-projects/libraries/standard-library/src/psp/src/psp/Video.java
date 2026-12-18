package psp;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Video
{
	public static final int WIDTH = 480, HEIGHT = 272, STRIDE = 512;
	private static final int FRAME_SIZE = STRIDE * HEIGHT * 4;
	private static int base, offset;

	@Link
	private static native int sceGeEdramGetAddr();

	@Link
	private static native int sceDisplaySetMode(int mode, int width, int height);

	@Link
	private static native int sceDisplaySetFrameBuf(int address, int stride, int format, int sync);

	@Link("sceDisplayWaitVblankStart")
	public static native int waitForVBlank();

	public static void init()
	{
		if (sceDisplaySetMode(0, WIDTH, HEIGHT) < 0)
			rte.DynamicRuntime.rtError();

		base = sceGeEdramGetAddr();
		offset = FRAME_SIZE;
	}

	public static int backBuffer()
	{
		// CPU writes through the uncached alias of the GE's video memory.
		return (base + offset) | 0x40000000;
	}

	public static void swap()
	{
		// Queue the 8888 surface for the next vertical blank before reusing the old page.
		if (sceDisplaySetFrameBuf(base + offset, STRIDE, 3, 1) < 0)
			rte.DynamicRuntime.rtError();

		waitForVBlank();
		offset = offset == 0 ? FRAME_SIZE : 0;
	}
}

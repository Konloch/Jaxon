package ps1;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Video
{
	public static final int WIDTH = 320, HEIGHT = 240;
	private static final int NTSC = 0;
	private static final int[] display = new int[5];
	private static final int[] pixels = new int[WIDTH * HEIGHT / 2];

	@Link
	private static native void ResetGraph(int mode);

	@Link
	private static native void SetVideoMode(int mode);

	@Link
	private static native void SetDispMask(int mask);

	@Link
	private static native void PutDispEnv(int address);

	@Link
	private static native int LoadImage(int rect, int data);

	@Link
	private static native int DrawSync(int mode);

	@Link
	public static native int VSync(int mode);

	public static void init()
	{
		ResetGraph(0);
		SetVideoMode(NTSC);
		SetDispMask(0);

		// DISPENV starts with a RECT of four halfwords. Use the default NTSC display range.
		display[0] = 0;
		display[1] = WIDTH | HEIGHT << 16;
	}

	public static int buffer()
	{
		return MAGIC.addr(pixels[0]);
	}

	public static void swap()
	{
		// Alternate the two VRAM pages while reusing one CPU-side DMA buffer.
		int address = MAGIC.addr(display[0]);
		LoadImage(address, buffer());
		DrawSync(0);
		VSync(0);
		PutDispEnv(address);
		SetDispMask(1);
		display[0] ^= HEIGHT << 16;
	}

	public static void close()
	{
		SetDispMask(0);
	}
}

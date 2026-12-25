package nds;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Video
{
	public static final int WIDTH = 256, HEIGHT = 192, VRAM = 0x06800000;
	private static final int POWCNT1 = 0x04000304, VRAMCNT_A = 0x04000240, DISPCNT = 0x04000000;
	private static final int DISPCNT_SUB = 0x04001000, BG_PALETTE_SUB = 0x05000400;
	public static final int SUB_BG = 0x06200000;
	private static final int VRAMCNT_C = 0x04000242;
	private static final int BG3CNT_SUB = 0x0400100E, BG3PA_SUB = 0x04001030;

	@Link
	private static native int threadIrqWait(boolean next, int mask);

	@Link
	public static native void armFillMem32(int dest, int value, int size);

	public static void init()
	{
		// Route engine A to the top screen and display VRAM bank A directly.
		MAGIC.wMem16(POWCNT1, (short) (MAGIC.rMem16(POWCNT1) | 0x8203));
		MAGIC.wMem8(VRAMCNT_A, (byte) 0x80);
		MAGIC.wMem32(DISPCNT, 0x00020000);

		// Leave the unused bottom display on its black backdrop.
		MAGIC.wMem16(BG_PALETTE_SUB, (short) 0);
		MAGIC.wMem32(DISPCNT_SUB, 0x00010000);
	}

	public static void initStacked()
	{
		init();

		// Bank C backs a 256 x 256 direct-color bitmap on engine B.
		MAGIC.wMem8(VRAMCNT_C, (byte) 0x84);
		MAGIC.wMem16(BG3CNT_SUB, (short) 0x4084);
		MAGIC.wMem32(BG3PA_SUB, 0x00000100);
		MAGIC.wMem32(BG3PA_SUB + 4, 0x01000000);
		MAGIC.wMem32(BG3PA_SUB + 8, 0);
		MAGIC.wMem32(BG3PA_SUB + 12, 0);
		MAGIC.wMem32(DISPCNT_SUB, 0x00010805);
	}

	public static void waitForVBlank()
	{
		threadIrqWait(true, 1);
	}

	public static void fill(int x, int y, int width, int height, int color)
	{
		if (x < 0 || y < 0 || width <= 0 || height <= 0 || x > WIDTH - width || y > HEIGHT - height)
			return;

		draw(VRAM, x, y, width, height, color);
	}

	public static void fillStacked(int x, int y, int width, int height, int color)
	{
		if (x < 0 || y < 0 || width <= 0 || height <= 0 || x > WIDTH - width || y > HEIGHT * 2 - height)
			return;

		if (y < HEIGHT)
		{
			int rows = height > HEIGHT - y ? HEIGHT - y : height;
			draw(VRAM, x, y, width, rows, color);
			y += rows;
			height -= rows;
		}

		// Bitmap backgrounds need bit 15 set for opaque pixels.
		if (height > 0)
			draw(SUB_BG, x, y - HEIGHT, width, height, color | 0x8000);
	}

	private static void draw(int base, int x, int y, int width, int height, int color)
	{
		int row = base + (y * WIDTH + x) * 2;
		int pair = (color & 0xFFFF) | color << 16;

		if (width == WIDTH)
		{
			armFillMem32(row, pair, width * height * 2);
			return;
		}

		// Keep the two unaligned edges as halfwords and fill the interior in pairs.
		int left = x & 1, right = (x + width) & 1;
		int size = (width - left - right) * 2;
		for (int i = 0; i < height; i++)
		{
			if (left != 0)
				MAGIC.wMem16(row, (short) color);

			if (size != 0)
				armFillMem32(row + left * 2, pair, size);

			if (right != 0)
				MAGIC.wMem16(row + (width - 1) * 2, (short) color);

			row += WIDTH * 2;
		}
	}
}

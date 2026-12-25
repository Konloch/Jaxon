package app;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class Main
{
	private static final int ACTION = 16, BACK = 32;

	@Link
	private static native int xboxInput();

	@Link
	private static native int XVideoGetFB();

	@Link
	private static native void XVideoWaitForVBlank();

	@Link
	private static native void XVideoFlushFB();

	public static void main(String[] args)
	{
		int frame = XVideoGetFB();
		for (int i = 0; i < 640 * 480; i++)
			MAGIC.wMem32(frame + i * 4, 0xFF101510);

		int previous = -1;
		while (true)
		{
			int keys = xboxInput();
			if ((keys & BACK) != 0)
				break;

			XVideoWaitForVBlank();

			int held = keys & ACTION;
			if (held != previous)
			{
				draw(frame, held == 0 ? 0xFF81D644 : 0xFFFFFFFF);
				XVideoFlushFB();
				previous = held;
			}
		}
	}

	private static void draw(int frame, int color)
	{
		for (int i = 0; i < 160; i++)
		{
			int row = frame + (160 + i) * 640 * 4;
			for (int x = 0; x < 20; x++)
			{
				MAGIC.wMem32(row + (230 + i + x) * 4, color);
				MAGIC.wMem32(row + (390 - i + x) * 4, color);
			}
		}
	}
}

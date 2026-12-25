package gba;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public class Video
{
	public static void mode3()
	{
		MAGIC.wMem16(0x04000000, (short) 0x403);
	}

	public static void waitForVBlank()
	{
		while (MAGIC.rMem16(0x04000006) >= 160)
		{
		}

		while (MAGIC.rMem16(0x04000006) < 160)
		{
		}
	}

	public static void fill(int x, int y, int width, int height, int color)
	{
		int row = 0x06000000 + (y * 240 + x) * 2;
		for (int i = 0; i < height; i++)
		{
			for (int j = 0; j < width; j++)
				MAGIC.wMem16(row + j * 2, (short) color);

			row += 480;
		}
	}
}

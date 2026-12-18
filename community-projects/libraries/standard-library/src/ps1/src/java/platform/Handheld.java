package java.platform;

import ps1.Input;
import ps1.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Handheld
{
	public static final int WIDTH = Video.WIDTH, HEIGHT = Video.HEIGHT;
	public static final int LEFT = Input.LEFT, RIGHT = Input.RIGHT, ACTION = Input.CROSS | Input.START, EXIT = Input.SELECT;
	private static boolean dirty;

	public static int readKeys()
	{
		return Input.held();
	}

	public static void present()
	{
		if (dirty)
		{
			Video.swap();
			dirty = false;
		}
		else
			Video.VSync(0);
	}

	public static void fill(int x, int y, int width, int height, int color)
	{
		if (x < 0 || y < 0 || width <= 0 || height <= 0 || x > WIDTH - width || y > HEIGHT - height)
			return;

		int rgb = (color >> 19 & 31) | (color >> 6 & 0x3E0) | (color << 7 & 0x7C00);
		int pair = rgb | rgb << 16;
		int address = Video.buffer() + (y * WIDTH + x) * 2;
		for (int row = 0; row < height; row++)
		{
			int dest = address, limit = address + width * 2;

			// R3000 word stores require alignment. Handle odd edges as halfwords.
			if ((dest & 2) != 0)
			{
				MAGIC.wMem16(dest, (short) rgb);
				dest += 2;
			}

			while (dest < limit - 2)
			{
				MAGIC.wMem32(dest, pair);
				dest += 4;
			}

			if (dest < limit)
				MAGIC.wMem16(dest, (short) rgb);

			address += WIDTH * 2;
		}

		dirty = true;
	}
}

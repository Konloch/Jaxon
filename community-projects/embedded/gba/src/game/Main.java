package game;

import gba.Input;
import gba.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	private static void letter(int x, int y, int bits, int size, int color)
	{
		for (int row = 0; row < 5; row++)
		{
			for (int column = 0; column < 5; column++)
			{
				if ((bits & 0x1000000) != 0)
					Video.fill(x + column * size, y + row * size, size, size, color);

				bits <<= 1;
			}
		}
	}

	private static void jaxon(int color)
	{
		letter(4, 80, 0x1F10A4C, 8, color);
		letter(52, 80, 0xE8FE31, 8, color);
		letter(100, 80, 0x1151151, 8, color);
		letter(148, 80, 0xE8C62E, 8, color);
		letter(196, 80, 0x11CD671, 8, color);
	}

	public static void main(String[] args)
	{
		Video.mode3();
		Video.fill(0, 0, 240, 160, 0x2042);

		// HELLO FROM
		letter(6, 40, 0x118FE31, 4, 0x7FFF);
		letter(30, 40, 0x1F87A1F, 4, 0x7FFF);
		letter(54, 40, 0x108421F, 4, 0x7FFF);
		letter(78, 40, 0x108421F, 4, 0x7FFF);
		letter(102, 40, 0xE8C62E, 4, 0x7FFF);
		letter(142, 40, 0x1F87A10, 4, 0x7FFF);
		letter(166, 40, 0x1E8FA51, 4, 0x7FFF);
		letter(190, 40, 0xE8C62E, 4, 0x7FFF);
		letter(214, 40, 0x11DD631, 4, 0x7FFF);
		jaxon(0x3BFF);

		boolean pressed = false;
		while (true)
		{
			Video.waitForVBlank();
			Input.scanKeys();

			boolean held = Input.keysHeld() != 0;
			if (held == pressed)
				continue;

			pressed = held;
			jaxon(pressed ? 0x7F46 : 0x3BFF);
		}
	}
}

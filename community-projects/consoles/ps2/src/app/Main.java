package app;

import ps2.Input;
import ps2.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	// Five rows of five pixels per letter in "HELLO FROM JAXON".
	private static final int[] message = {
			0x118FE31, 0x1F87A1F, 0x108421F, 0x108421F, 0xE8C62E, 0, 0x1F87A10, 0x1E8FA51,
			0xE8C62E, 0x11DD631, 0, 0x1F10A4C, 0xE8FE31, 0x1151151, 0xE8C62E, 0x11CD671
	};

	public static void main(String[] args)
	{
		Video.init();
		Input.init();

		int frame = Video.backBuffer();
		for (int i = 0; i < Video.WIDTH * Video.HEIGHT; i++)
			MAGIC.wMem32(frame + i * 4, 0xFF301A0D);

		int previous = -1;
		while (true)
		{
			int keys = Input.held();
			if ((keys & Input.SELECT) != 0)
				break;

			int held = keys & (Input.CROSS | Input.START);
			if (held != previous)
			{
				draw(frame, held == 0 ? 0xFFFFFFFF : 0xFFA0E542);
				previous = held;
			}

			Video.swap();
		}

		Input.close();
		Video.close();
	}

	private static void draw(int frame, int color)
	{
		for (int i = 0; i < message.length; i++)
			for (int y = 0; y < 20; y++)
				for (int x = 0; x < 20; x++)
					if ((message[i] & (0x1000000 >> (y / 4 * 5 + x / 4))) != 0)
						MAGIC.wMem32(frame + ((214 + y) * Video.WIDTH + 130 + i * 24 + x) * 4, color);
	}
}

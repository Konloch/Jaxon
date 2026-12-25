package app;

import ps1.Input;
import ps1.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	public static void main(String[] args)
	{
		Video.init();
		Input.init();

		int previous = -1;
		while (true)
		{
			int keys = Input.held();
			if ((keys & Input.SELECT) != 0)
				break;

			int held = keys & (Input.CROSS | Input.START);
			if (held != previous)
			{
				int color = held == 0 ? 0x001F001F : 0x03E003E0;
				int address = Video.buffer();
				for (int i = 0; i < Video.WIDTH * Video.HEIGHT / 2; i++)
					MAGIC.wMem32(address + i * 4, color);

				Video.swap();
				previous = held;
			}
			else
				Video.VSync(0);
		}

		Input.close();
		Video.close();
	}
}

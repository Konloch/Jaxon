package app;

import nds.Input;
import nds.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	public static void main(String[] args)
	{
		Video.init();

		int previous = -1;
		while (true)
		{
			Video.waitForVBlank();
			Input.scanKeys();

			int held = Input.keysHeld() & Input.A;
			if (held != previous)
				Video.fill(0, 0, Video.WIDTH, Video.HEIGHT, held == 0 ? 0x001F : 0x03E0);

			previous = held;
		}
	}
}

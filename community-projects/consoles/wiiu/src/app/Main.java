package app;

import wiiu.GamePad;
import wiiu.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	private static void show(boolean pressed)
	{
		Video.clear(Video.TV, pressed ? 0x155A42FF : 0x102038FF);
		Video.print(Video.TV, 4, 4, "Hello from Jaxon");
		Video.flip(Video.TV);

		Video.clear(Video.GAMEPAD, 0x102038FF);
		Video.print(Video.GAMEPAD, 4, 4, pressed ? "Release A to exit." : "Press A on the GamePad.");
		Video.flip(Video.GAMEPAD);
	}

	public static void main(String[] args)
	{
		Video.init();
		show(false);

		boolean pressed = false;
		while (Video.running())
		{
			int keys = GamePad.read();
			if ((keys & GamePad.A) != 0)
			{
				if (!pressed)
					show(true);

				pressed = true;
			}
			else if (pressed)
				break;
		}

		Video.close();
	}
}

package app;

import java.platform.GameCanvas;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main extends GameCanvas
{
	// Five rows of five pixels per letter in "HELLO FROM JAXON".
	private static final int[] message = {
			0x118FE31, 0x1F87A1F, 0x108421F, 0x108421F, 0xE8C62E, 0, 0x1F87A10, 0x1E8FA51,
			0xE8C62E, 0x11DD631, 0, 0x1F10A4C, 0xE8FE31, 0x1151151, 0xE8C62E, 0x11CD671
	};
	private boolean held;

	public static void main(String[] args)
	{
		new Main().run("Hello from Jaxon", 320, 224);
	}

	@Override
	protected void keyChanged(int key, boolean pressed)
	{
		if (key == ACTION)
			held = pressed;
	}

	@Override
	protected void lostFocus()
	{
		held = false;
	}

	@Override
	protected void draw()
	{
		fillRect(0, 0, 320, 224, 0xFF0D1A30);

		int color = held ? 0xFF42E5A0 : 0xFFFFFFFF;
		for (int i = 0; i < message.length; i++)
			for (int row = 0; row < 5; row++)
				for (int col = 0; col < 5; col++)
					if ((message[i] & (0x1000000 >> (row * 5 + col))) != 0)
						fillRect(65 + i * 12 + col * 2, 107 + row * 2, 2, 2, color);
	}
}

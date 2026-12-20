package app;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class Panel
{
	private static final Color INK = new Color(0x16253F), PAPER = new Color(0xFFF9E9), GOLD = new Color(0xFFCB58);
	private static final Color DESK = new Color(0x8ACBC3), DOT = new Color(0x60ABA8), SHADE = new Color(0x37747E);
	private static final Color FOCUS = new Color(0xFFECAD), TRACK = new Color(0xB5C7CB), MINT = new Color(0x50D6AC);
	private static final Color SKY = new Color(0x88D9F4), HAZE = new Color(0xFFDEAA), PEAK = new Color(0x538DA4);
	private static final Color DUSK = new Color(0x29305F), GLOW = new Color(0x875A98), RIDGE = new Color(0x484984);
	private static final Color LAKE = new Color(0x49BEC3), DEEP = new Color(0x32558C), PINE = new Color(0x175565);
	// Each hexadecimal digit describes one row of a four-pixel letter, A through Z.
	private static final int[] alphabet = {
			0x699F99, 0xE9E99E, 0x788887, 0xE9999E, 0xF8E88F, 0xF8E888, 0x788B97, 0x99F999, 0xE4444E,
			0x711196, 0x9ACCA9, 0x88888F, 0x9FF999, 0x9DDBB9, 0x699996, 0xE99E88, 0x6999B7, 0xE99EA9,
			0x78611E, 0xF44444, 0x999996, 0x999966, 0x999FF9, 0x996699, 0x996444, 0xF1248F};
	private final Graphics graphics;
	private final int scale;
	private int lastSelected = -1, lastPosition;
	private boolean lastNight;

	Panel(BufferedImage image)
	{
		graphics = image.getGraphics();
		scale = image.getWidth() / 240;
	}

	boolean draw(int selected, boolean night, int position)
	{
		if (selected == lastSelected && position == lastPosition && night == lastNight)
			return false;

		if (lastSelected == -1)
			window();

		if (lastSelected == -1 || night != lastNight || position != lastPosition)
			landscape(night, position);

		controls(selected, night, position);
		lastSelected = selected;
		lastPosition = position;
		lastNight = night;
		return true;
	}

	private void window()
	{
		rect(0, 0, 240, 160, DESK);

		for (int x = 3; x < 240; x += 8)
			for (int y = 3; y < 160; y += 8)
				if (x < 16 || x > 223 || y < 9 || y > 150)
					rect(x, y, 1, 1, DOT);

		rect(19, 12, 208, 141, SHADE);
		rect(15, 8, 208, 141, INK);
		rect(17, 26, 204, 121, PAPER);
		rect(23, 13, 9, 8, MINT);
		rect(25, 15, 5, 4, INK);
		text("JAXON FRAME", 39, 14, PAPER);
		rect(192, 15, 4, 4, MINT);
		rect(200, 15, 4, 4, PAPER);
		rect(208, 15, 4, 4, GOLD);
	}

	private void controls(int selected, boolean night, int position)
	{
		rect(22, 84, 196, 58, PAPER);
		rect(22, 84 + selected * 20, 196, 18, FOCUS);
		rect(22, 84 + selected * 20, 3, 18, INK);
		text("NIGHT MODE", 31, 90, INK);
		text(night ? "ON" : "OFF", 161, 90, INK);
		rect(183, 87, 28, 12, INK);
		rect(184, 88, 26, 10, night ? MINT : TRACK);
		rect(night ? 199 : 185, 89, 10, 8, INK);
		rect(night ? 200 : 186, 90, 8, 6, PAPER);

		text("ORBIT", 31, 110, INK);
		rect(113, 111, 96, 4, TRACK);
		rect(113, 111, position * 12, 4, SHADE);

		for (int i = 0; i <= 8; i++)
			rect(113 + i * 12, 116, 1, 2, INK);

		rect(109 + position * 12, 107, 9, 12, INK);
		rect(110 + position * 12, 108, 7, 10, GOLD);
		rect(30, 126, 181, 15, INK);
		rect(31, 127, 179, 12, selected == 2 ? GOLD : MINT);
		text("RESET SCENE", 88, 130, INK);
	}

	private void landscape(boolean night, int position)
	{
		Color sky = night ? DUSK : SKY, light = night ? PAPER : GOLD;
		rect(22, 31, 196, 48, INK);
		rect(23, 32, 194, 32, sky);
		rect(23, 57, 194, 7, night ? GLOW : HAZE);

		if (night)
		{
			for (int i = 0; i < 22; i++)
				rect(27 + i * 43 % 186, 35 + i * 17 % 20, 1, 1, PAPER);
		}
		else
		{
			cloud(37, 41);
			cloud(113, 46);
			cloud(187, 38);
		}

		int x = 40 + position * 20, y = 42 + (position - 4) * (position - 4) / 2;
		rect(x - 5, y - 7, 10, 14, light);
		rect(x - 7, y - 5, 14, 10, light);
		rect(x - 6, y - 6, 12, 12, light);

		if (night)
		{
			rect(x - 2, y - 7, 8, 10, sky);
			rect(x, y - 5, 7, 6, sky);
		}

		Color mountain = night ? RIDGE : PEAK;
		for (int i = 0; i < 20; i++)
		{
			rect(68 - i * 2, 44 + i, i * 4 + 2, 1, i < 5 ? PAPER : mountain);
			rect(144 - i * 2, 44 + i, i * 4 + 2, 1, i < 4 ? PAPER : mountain);
			rect(102 - i, 54 + i / 2, i * 2, 1, mountain);
		}

		rect(23, 64, 194, 14, night ? DEEP : LAKE);
		rect(x - 9, 66, 18, 1, light);
		rect(x - 5, 69, 12, 1, light);
		rect(x - 4, 73, 6, 1, light);

		for (int i = 0; i < 8; i++)
		{
			int size = 8 - i;
			tree(31 + i * 9, size + i % 3, night ? INK : PINE);
			tree(209 - i * 8, size + i % 2, night ? INK : PINE);
		}
	}

	private void cloud(int x, int y)
	{
		rect(x, y, 21, 2, PAPER);
		rect(x + 5, y - 2, 12, 2, PAPER);
		rect(x + 8, y - 4, 6, 2, PAPER);
	}

	private void tree(int x, int size, Color color)
	{
		for (int i = 0; i < size; i++)
			rect(x - i, 78 - (size - i) * 3, i * 2 + 1, 3, color);
	}

	private void text(String value, int x, int y, Color color)
	{
		for (int i = 0; i < value.length(); i++)
		{
			char letter = value.charAt(i);
			if (letter == ' ')
				continue;

			int bits = alphabet[letter - 'A'];
			for (int row = 0; row < 6; row++)
				for (int col = 0; col < 4; col++)
					if ((bits & (0x800000 >> (row * 4 + col))) != 0)
						rect(x + i * 6 + col, y + row, 1, 1, color);
		}
	}

	private void rect(int x, int y, int w, int h, Color color)
	{
		graphics.setColor(color);
		graphics.fillRect(x * scale, y * scale, w * scale, h * scale);
	}
}

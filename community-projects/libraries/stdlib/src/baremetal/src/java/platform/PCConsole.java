package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class PCConsole extends InputStream implements Console
{
	private static final int VIDEO = 0xB8000, WIDTH = 80, CELLS = WIDTH * 25;
	private int cursor = -1;
	private boolean extended, leftShift, rightShift, caps;

	@Override
	public boolean utf16()
	{
		return true;
	}

	@Override
	public InputStream standardInput()
	{
		return this;
	}

	private void clear(int start)
	{
		for (int i = start; i < CELLS; i++)
			MAGIC.wMem16(VIDEO + i * 2, (short) 0x0720);
	}

	@Override
	public void print(int stream, int value)
	{
		if (cursor < 0)
		{
			clear(0);
			cursor = 0;
		}

		if (value == '\n')
			cursor += WIDTH - cursor % WIDTH;
		else if (value == '\r')
			cursor -= cursor % WIDTH;
		else if (value == '\t')
			cursor += 8 - cursor % 8;
		else if (value == '\b')
		{
			if (cursor > 0)
				cursor--;
		}
		else
		{
			if (value < 32 || value > 126)
				value = '?';

			int color = stream == 2 ? 0x0C00 : 0x0700;
			MAGIC.wMem16(VIDEO + cursor * 2, (short) (color | value));
			cursor++;
		}

		if (cursor >= CELLS)
		{
			for (int i = WIDTH; i < CELLS; i++)
				MAGIC.wMem16(VIDEO + (i - WIDTH) * 2, MAGIC.rMem16(VIDEO + i * 2));

			cursor -= WIDTH;
			clear(cursor);
		}

		MAGIC.wIOs8(0x3D4, (byte) 14);
		MAGIC.wIOs8(0x3D5, (byte) (cursor >> 8));
		MAGIC.wIOs8(0x3D4, (byte) 15);
		MAGIC.wIOs8(0x3D5, (byte) cursor);
	}

	@Override
	public int read()
	{
		// US keyboard with the controller's default scan code set 1 translation.
		String normal = "  1234567890-=  qwertyuiop[]  asdfghjkl;'` \\zxcvbnm,./";
		String shifted = "  !@#$%^&*()_+  QWERTYUIOP{}  ASDFGHJKL:\"~ |ZXCVBNM<>?";

		while (true)
		{
			int status = MAGIC.rIOs8(0x64);
			if ((status & 1) == 0)
				continue;

			int code = MAGIC.rIOs8(0x60) & 255;
			if ((status & 32) != 0)
				continue;

			if (extended)
			{
				extended = false;

				if (code == 28)
					return '\n';

				continue;
			}

			if (code == 224)
				extended = true;
			else if (code == 42 || code == 170)
				leftShift = code == 42;
			else if (code == 54 || code == 182)
				rightShift = code == 54;
			else if (code == 58)
				caps = !caps;
			else if (code == 1)
				return 27;
			else if (code == 14)
				return '\b';
			else if (code == 15)
				return '\t';
			else if (code == 28)
				return '\n';
			else if (code == 57)
				return ' ';
			else if (code < normal.length())
			{
				char c = normal.charAt(code);
				if (c == ' ')
					continue;

				boolean shift = leftShift || rightShift;
				if (caps && c >= 'a' && c <= 'z')
					shift = !shift;

				return shift ? shifted.charAt(code) : c;
			}
		}
	}
}

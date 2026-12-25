package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class BitmapFont
{
	// Printable ASCII, one byte per row, top row in the low byte and bit 4 on the left.
	private static final int[] GLYPHS = {
		0x00000000, 0x00000000, // space
		0x04040404, 0x00040004, // !
		0x000A0A0A, 0x00000000, // "
		0x0A1F0A0A, 0x000A0A1F, // #
		0x0E140F04, 0x00041E05, // $
		0x04021918, 0x00031308, // %
		0x0814120C, 0x000D1215, // &
		0x00080404, 0x00000000, // '
		0x08080402, 0x00020408, // (
		0x02020408, 0x00080402, // )
		0x0E150400, 0x00000415, // *
		0x1F040400, 0x00000404, // +
		0x00000000, 0x00080404, // ,
		0x1F000000, 0x00000000, // -
		0x00000000, 0x00040000, // .
		0x04020100, 0x00001008, // /
		0x1513110E, 0x000E1119, // 0
		0x04040C04, 0x000E0404, // 1
		0x0201110E, 0x001F0804, // 2
		0x0E01011E, 0x001E0101, // 3
		0x120A0602, 0x0002021F, // 4
		0x1E10101F, 0x001E0101, // 5
		0x1E10100E, 0x000E1111, // 6
		0x0402011F, 0x00080808, // 7
		0x0E11110E, 0x000E1111, // 8
		0x0F11110E, 0x000E0101, // 9
		0x00040000, 0x00000400, // :
		0x00040000, 0x00080404, // ;
		0x10080402, 0x00020408, // <
		0x001F0000, 0x0000001F, // =
		0x01020408, 0x00080402, // >
		0x0201110E, 0x00040004, // ?
		0x1517110E, 0x000E1017, // @
		0x1F11110E, 0x00111111, // A
		0x1E11111E, 0x001E1111, // B
		0x1010110E, 0x000E1110, // C
		0x1111111E, 0x001E1111, // D
		0x1E10101F, 0x001F1010, // E
		0x1E10101F, 0x00101010, // F
		0x1710110E, 0x000E1111, // G
		0x1F111111, 0x00111111, // H
		0x0404040E, 0x000E0404, // I
		0x02020207, 0x000C1202, // J
		0x18141211, 0x00111214, // K
		0x10101010, 0x001F1010, // L
		0x15151B11, 0x00111111, // M
		0x13151911, 0x00111111, // N
		0x1111110E, 0x000E1111, // O
		0x1E11111E, 0x00101010, // P
		0x1111110E, 0x000D1215, // Q
		0x1E11111E, 0x00111214, // R
		0x0E10100F, 0x001E0101, // S
		0x0404041F, 0x00040404, // T
		0x11111111, 0x000E1111, // U
		0x11111111, 0x00040A11, // V
		0x15111111, 0x000A1515, // W
		0x040A1111, 0x0011110A, // X
		0x040A1111, 0x00040404, // Y
		0x0402011F, 0x001F1008, // Z
		0x0808080E, 0x000E0808, // [
		0x04081000, 0x00000102, // backslash
		0x0202020E, 0x000E0202, // ]
		0x00110A04, 0x00000000, // ^
		0x00000000, 0x001F0000, // _
		0x00020408, 0x00000000, // `
		0x010E0000, 0x000F110F, // a
		0x19161010, 0x001E1111, // b
		0x110E0000, 0x000E1110, // c
		0x130D0101, 0x000F1111, // d
		0x110E0000, 0x000E101F, // e
		0x1C080906, 0x00080808, // f
		0x110F0000, 0x000E010F, // g
		0x19161010, 0x00111111, // h
		0x040C0004, 0x000E0404, // i
		0x02060002, 0x000C1202, // j
		0x14121010, 0x00121418, // k
		0x0404040C, 0x000E0404, // l
		0x151A0000, 0x00151515, // m
		0x19160000, 0x00111111, // n
		0x110E0000, 0x000E1111, // o
		0x111E0000, 0x0010101E, // p
		0x110F0000, 0x0001010F, // q
		0x19160000, 0x00101010, // r
		0x100F0000, 0x001E010E, // s
		0x081C0808, 0x00060908, // t
		0x11110000, 0x000D1311, // u
		0x11110000, 0x00040A11, // v
		0x11110000, 0x000A1515, // w
		0x0A110000, 0x00110A04, // x
		0x11110000, 0x000E010F, // y
		0x021F0000, 0x001F0804, // z
		0x08040402, 0x00020404, // {
		0x04040404, 0x00040404, // |
		0x02040408, 0x00080404, // }
		0x15090000, 0x00000012 // ~
	};

	static void draw(Graphics graphics, String text, int x, int baseline, int scale)
	{
		if (text == null || baseline <= 0 || scale <= 0 || scale > 0x7FFFFFFF / 7)
			return;

		int top = baseline - 7 * scale;
		int advance = 6 * scale;
		for (int i = 0; i < text.length(); i++)
		{
			if (x > 0x7FFFFFFF - advance)
				return;

			int code = text.charAt(i);

			if (code >= 0xD800 && code <= 0xDBFF)
			{
				code = text.codePointAt(i);

				if (code > 0xFFFF)
					i++;
			}

			if (x > -advance)
				drawChar(graphics, code, x, top, scale);

			x += advance;
		}
	}

	static void drawChar(Graphics graphics, int code, int x, int top, int scale)
	{
		if (code == 32)
			return;

		if (code < 32 || code > 126)
		{
			if (code > 126 && PlatformFont.draw(graphics, code, x, top, scale))
				return;

			code = '?';
		}

		int index = (code - 32) * 2;
		for (int row = 0; row < 7; row++)
		{
			int bits = GLYPHS[index + (row >> 2)] >> ((row & 3) * 8) & 31;
			int col = 0;
			while (bits != 0)
			{
				while ((bits & 16) == 0)
				{
					bits <<= 1;
					col++;
				}

				int start = col;
				while ((bits & 16) != 0)
				{
					bits = bits << 1 & 31;
					col++;
				}

				graphics.fillRect(x + start * scale, top + row * scale, (col - start) * scale, scale);
			}
		}
	}
}

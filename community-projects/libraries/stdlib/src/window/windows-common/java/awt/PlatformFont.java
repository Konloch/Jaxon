package java.awt;

/**
 * @author Konloch
 * @date 12/20/2026
 */
final class PlatformFont
{
	private static int[] keys, rows;
	private static byte[] pixels;
	private static char[] text, font;

	static boolean draw(Graphics graphics, int code, int x, int top, int scale)
	{
		if (!Character.isValidCodePoint(code) || code >= 0xD800 && code <= 0xDFFF)
			return false;

		if (Character.isSpaceChar(code))
			return true;

		if (keys == null)
		{
			// LOGFONTW with a 36 pixel em and DEFAULT_CHARSET.
			font = new char[46];
			font[0] = (char) 0xFFDC;
			font[1] = (char) 0xFFFF;
			font[8] = (char) 400;
			font[11] = (char) 256;
			text = new char[2];
			pixels = new byte[512];
			rows = new int[128 * 28];
			keys = new int[128];
		}

		// Keep up to four samples per bitmap font pixel in the scaled glyphs.
		int size = scale > 0x7FFFFFFF / 28 ? 1 : Math.min(scale, 4);
		int key = code << 3 | size;
		int slot = (code ^ code >> 7 ^ size * 31) & 127;
		int offset = slot * 28;

		if (keys[slot] != key)
		{
			if (!render(code))
				return false;

			sample(offset, size);
			keys[slot] = key;
		}

		for (int row = 0; row < size * 7; row++)
		{
			int bits = rows[offset + row];
			int y = row * scale / size;
			int height = (row + 1) * scale / size - y;
			int col = 0;
			while (bits != 0)
			{
				while ((bits & 1) == 0)
				{
					bits >>= 1;
					col++;
				}

				int start = col;
				while ((bits & 1) != 0)
				{
					bits >>= 1;
					col++;
				}

				int left = start * scale / size;
				graphics.fillRect(x + left, top + y, col * scale / size - left, height);
			}
		}

		return true;
	}

	private static boolean render(int code)
	{
		String name = code >= 0x1F000 && code < 0x1FB00 ? "Segoe UI Emoji" : "Segoe UI";
		name.getChars(0, name.length(), font, 14);
		font[14 + name.length()] = 0;
		int length = Character.toChars(code, text, 0);
		long bitmap = 0, face = 0;
		long dc = (long) WinFont.CreateCompatibleDC(0);

		try
		{
			if (dc == 0)
				return false;

			bitmap = (long) WinFont.CreateBitmap(64, 64, 1, 1, 0);
			face = (long) WinFont.CreateFontIndirectW(MAGIC.addr(font[0]));

			if (bitmap == 0 || face == 0)
				return false;

			if (WinFont.SelectObject(WinFont.pointer(dc), WinFont.pointer(bitmap)) == 0
					|| WinFont.SelectObject(WinFont.pointer(dc), WinFont.pointer(face)) == 0)
				return false;

			// Black text on a white monochrome memory bitmap.
			if (WinFont.PatBlt(WinFont.pointer(dc), 0, 0, 64, 64, 0x00FF0062) == 0
					|| WinFont.TextOutW(WinFont.pointer(dc), 6, 0, MAGIC.addr(text[0]), length) == 0)
				return false;

			return WinFont.GetBitmapBits(WinFont.pointer(bitmap), pixels.length, MAGIC.addr(pixels[0])) == pixels.length;
		}
		finally
		{
			// Release the selections before deleting the bitmap and font.
			if (dc != 0)
				WinFont.DeleteDC(WinFont.pointer(dc));

			if (face != 0)
				WinFont.DeleteObject(WinFont.pointer(face));

			if (bitmap != 0)
				WinFont.DeleteObject(WinFont.pointer(bitmap));
		}
	}

	private static boolean ink(int x, int y)
	{
		return (pixels[y * 8 + (x >> 3)] & 128 >> (x & 7)) == 0;
	}

	private static void sample(int offset, int size)
	{
		int left = 64, top = 64, right = 0, bottom = 0;
		for (int y = 0; y < 64; y++)
		{
			for (int x = 0; x < 64; x++)
			{
				if (!ink(x, y))
					continue;

				left = Math.min(left, x);
				top = Math.min(top, y);
				right = Math.max(right, x + 1);
				bottom = Math.max(bottom, y + 1);
			}
		}

		// Keep narrow letters and punctuation from filling the entire cell.
		if (right > left && right - left < 14)
		{
			left = Math.max(0, (left + right - 14) / 2);
			right = Math.min(64, left + 14);
		}

		if (bottom > top && bottom - top < 16)
		{
			top = Math.min(top, 19);
			bottom = Math.max(bottom, 36);
		}

		int width = size * 5, height = size * 7;
		for (int row = 0; row < height; row++)
		{
			int bits = 0;
			int y1 = top + row * (bottom - top) / height;
			int y2 = Math.max(y1 + 1, top + (row + 1) * (bottom - top) / height);

			for (int col = 0; col < width && right > left; col++)
			{
				int x1 = left + col * (right - left) / width;
				int x2 = Math.max(x1 + 1, left + (col + 1) * (right - left) / width);

				int count = 0;
				for (int y = y1; y < y2; y++)
					for (int x = x1; x < x2; x++)
						if (ink(x, y))
							count++;

				if (count * 3 >= (x2 - x1) * (y2 - y1))
					bits |= 1 << col;
			}

			rows[offset + row] = bits;
		}
	}
}

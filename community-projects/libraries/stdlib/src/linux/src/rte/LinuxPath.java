package rte;

/**
 * @author Konloch
 * @since 12/8/2026
 */
class LinuxPath
{
	static byte[] bytes(String path)
	{
		if (path == null || path.length() == 0)
			return null;
		byte[] bytes = new byte[path.length() * 3 + 1];
		int n = 0;
		for (int i = 0; i < path.length(); i++)
		{
			int c = path.charAt(i);
			if (c == 0)
				return null;
			if (c < 0x80)
				bytes[n++] = (byte) c;
			else if (c < 0x800)
			{
				bytes[n++] = (byte) (0xC0 | c >> 6);
				bytes[n++] = (byte) (0x80 | (c & 63));
			}
			else if (c >= 0xD800 && c < 0xDC00)
			{
				if (++i >= path.length())
					return null;
				int low = path.charAt(i);
				if (low < 0xDC00 || low > 0xDFFF)
					return null;
				c = 0x10000 + ((c - 0xD800) << 10) + low - 0xDC00;
				bytes[n++] = (byte) (0xF0 | c >> 18);
				bytes[n++] = (byte) (0x80 | ((c >> 12) & 63));
				bytes[n++] = (byte) (0x80 | ((c >> 6) & 63));
				bytes[n++] = (byte) (0x80 | (c & 63));
			}
			else if (c >= 0xDC80 && c <= 0xDCFF)
				bytes[n++] = (byte) c;
			else if (c >= 0xDC00 && c <= 0xDFFF)
				return null;
			else
			{
				bytes[n++] = (byte) (0xE0 | c >> 12);
				bytes[n++] = (byte) (0x80 | ((c >> 6) & 63));
				bytes[n++] = (byte) (0x80 | (c & 63));
			}
		}
		return bytes;
	}

	static String string(long address)
	{
		int length = 0;
		while (LinNative.readByte(address + length) != 0)
			length++;

		return string(address, length);
	}

	static String string(long address, int length)
	{
		char[] result = new char[length];
		int count = 0;
		for (int i = 0; i < length; i++)
		{
			int lead = LinNative.readByte(address + i) & 255;

			if (lead < 128)
			{
				result[count++] = (char) lead;
				continue;
			}

			int extra = lead < 0xC2 ? 0 : lead < 0xE0 ? 1 : lead < 0xF0 ? 2 : lead < 0xF5 ? 3 : 0;
			int c = lead & (0x7F >> (extra + 1));

			int j = 0;
			while (j < extra && i + 1 + j < length)
			{
				int next = LinNative.readByte(address + i + 1 + j) & 255;
				if ((next & 0xC0) != 0x80)
					break;

				c = (c << 6) | (next & 63);
				j++;
			}

			if (extra == 0 || j != extra || (extra == 2 && c < 0x800) || (extra == 3 && c < 0x10000)
					|| (c >= 0xD800 && c <= 0xDFFF) || c > 0x10FFFF)
			{
				result[count++] = (char) (0xDC00 | lead);
				continue;
			}

			i += extra;

			if (c < 0x10000)
				result[count++] = (char) c;
			else
			{
				c -= 0x10000;
				result[count++] = (char) (0xD800 | c >> 10);
				result[count++] = (char) (0xDC00 | (c & 1023));
			}
		}

		return new String(result, count);
	}
}

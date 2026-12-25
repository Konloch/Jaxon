package rte;

public class UTF8
{
	//Return the character count, or -position - 1 at the first malformed sequence in strict mode.
	public static int decode(byte[] data, int pos, int end, char[] output, boolean replace)
	{
		int size = 0;
		while (pos < end)
		{
			int start = pos;
			int first = data[pos++] & 255;

			if (first < 128)
			{
				output[size++] = (char) first;
				continue;
			}

			int count = first < 194 || first > 244 ? -1 : first < 224 ? 1 : first < 240 ? 2 : 3;
			int value = first & (127 >> (count + 1));
			int read = 0;
			while (read < count && pos < end)
			{
				int next = data[pos] & 255;

				if ((next & 192) != 128)
					break;

				if (read == 0 && (first == 0xE0 && next < 0xA0 || first == 0xF0 && next < 0x90 || first == 0xF4 && next > 0x8F))
					break;

				value = (value << 6) | (next & 63);
				pos++;
				read++;
			}

			if (read != count || (value >= 0xD800 && value <= 0xDFFF))
			{
				if (!replace)
					return -start - 1;

				output[size++] = (char) 0xFFFD;
			}
			else if (value < 65536)
				output[size++] = (char) value;
			else
			{
				value -= 65536;
				output[size++] = (char) (0xD800 + (value >> 10));
				output[size++] = (char) (0xDC00 + (value & 1023));
			}
		}

		return size;
	}
}

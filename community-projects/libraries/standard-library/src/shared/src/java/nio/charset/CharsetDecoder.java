package java.nio.charset;

import java.nio.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class CharsetDecoder
{
	public CharBuffer decode(ByteBuffer input) throws CharacterCodingException
	{
		byte[] data = input.array();
		char[] output = new char[data.length - input.position()];
		int pos = input.position(), size = 0;
		while (pos < data.length)
		{
			int first = data[pos] & 255;
			int count = first < 128 ? 0 : first >= 194 && first <= 223 ? 1 : first >= 224 && first <= 239 ? 2 : first >= 240 && first <= 244 ? 3 : -1;
			if (count < 0 || pos + count >= data.length)
				throw new CharacterCodingException();

			int value = first & (count == 0 ? 127 : 127 >> (count + 1));
			for (int i = 1; i <= count; i++)
			{
				int next = data[pos + i] & 255;
				if ((next & 192) != 128)
					throw new CharacterCodingException();

				value = (value << 6) | (next & 63);
			}

			if ((count == 2 && value < 2048) || (count == 3 && value < 65536) || (value >= 0xD800 && value <= 0xDFFF) || value > 0x10FFFF)
				throw new CharacterCodingException();

			if (value < 65536)
				output[size++] = (char) value;
			else
			{
				value -= 65536;
				output[size++] = (char) (0xD800 + (value >> 10));
				output[size++] = (char) (0xDC00 + (value & 1023));
			}

			pos += count + 1;
			input.position(pos);
		}

		return CharBuffer.wrap(new String(output, 0, size));
	}
}

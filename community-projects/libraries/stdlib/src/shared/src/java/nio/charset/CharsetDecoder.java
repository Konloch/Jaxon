package java.nio.charset;

import java.nio.*;
import rte.UTF8;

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
		int size = UTF8.decode(data, input.position(), data.length, output, false);

		if (size < 0)
		{
			input.position(-size - 1);
			throw new CharacterCodingException();
		}

		input.position(data.length);

		return CharBuffer.wrap(new String(output, 0, size));
	}
}

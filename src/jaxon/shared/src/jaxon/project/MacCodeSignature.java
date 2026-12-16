package jaxon.project;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

//Embedded ad hoc SHA-256 CodeDirectory as documented by XNU's cs_blobs.h.
/**
 * @author Konloch
 * @since 12/10/2026
 */
class MacCodeSignature
{
	private static final int HEADER = 88, PAGE = 4096;
	private static final byte[] IDENTIFIER = {'j', 'a', 'x', 'o', 'n', '.', 'b', 'u', 'i', 'l', 'd', 0};

	static int length(int limit)
	{
		return 20 + HEADER + IDENTIFIER.length + ((limit + PAGE - 1) / PAGE) * 32;
	}

	static void sign(byte[] image, int limit, int textSize)
	{
		sign(image, limit, textSize, true);
	}

	static void sign(byte[] image, int limit, int textSize, boolean executable)
	{
		int slots = (limit + PAGE - 1) / PAGE;
		int size = length(limit);
		ByteBuffer out = ByteBuffer.wrap(image).order(ByteOrder.BIG_ENDIAN);
		out.position(limit);

		out.putInt(0xfade0cc0).putInt(size).putInt(1).putInt(0).putInt(20);
		out.putInt(0xfade0c02).putInt(size - 20).putInt(0x20400).putInt(2);
		out.putInt(HEADER + IDENTIFIER.length).putInt(HEADER).putInt(0).putInt(slots).putInt(limit);
		out.put((byte) 32).put((byte) 2).put((byte) 0).put((byte) 12);
		out.putInt(0).putInt(0).putInt(0).putInt(0).putLong(0);
		out.putLong(0).putLong(textSize).putLong(executable ? 1 : 0).put(IDENTIFIER);

		Sha256 digest = new Sha256();
		for (int offset = 0; offset < limit; offset += PAGE)
		{
			digest.update(image, offset, Math.min(PAGE, limit - offset));
			out.put(digest.digest());
		}
	}
}

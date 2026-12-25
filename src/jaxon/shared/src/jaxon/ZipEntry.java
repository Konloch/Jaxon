package jaxon;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class ZipEntry
{
	static void write(ByteBuffer files, ByteBuffer directory, String path, byte[] data, int alignment, int mode)
	{
		byte[] name = path.getBytes(StandardCharsets.UTF_8);
		int offset = files.position();
		int extra = -(offset + 30 + name.length) & (alignment - 1);

		if (extra != 0 && extra < 6)
			extra += alignment;

		CRC32 crc = new CRC32();
		crc.update(data, 0, data.length);

		files.putInt(0x04034B50).putInt(20).putInt(0).putShort((short) 33);
		files.putInt((int) crc.getValue()).putInt(data.length).putInt(data.length);
		files.putShort((short) name.length).putShort((short) extra).put(name);

		if (extra != 0)
		{
			files.putShort((short) 0xD935).putShort((short) (extra - 4)).putShort((short) alignment);
			files.position(files.position() + extra - 6);
		}

		files.put(data);

		directory.putInt(0x02014B50).putShort((short) (mode == 0 ? 20 : 0x314));
		directory.put(files.array(), offset + 4, 24);
		directory.putInt(0).putInt(0).putInt(mode << 16).putInt(offset).put(name);
	}
}

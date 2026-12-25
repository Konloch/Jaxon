package java.util.zip;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class CRC32
{
	private static int[] crcTable;
	private int value = -1;

	private static int[] table()
	{
		int[] crcTable = new int[256];
		for (int i = 0; i < 256; i++)
		{
			int v = i;
			for (int j = 0; j < 8; j++)
				v = (v >>> 1) ^ ((v & 1) == 0 ? 0 : 0xEDB88320);

			crcTable[i] = v;
		}

		return crcTable;
	}

	public void update(byte[] data, int offset, int length)
	{
		if (offset < 0 || length < 0 || offset > data.length - length)
			throw new IndexOutOfBoundsException("Invalid CRC input");

		if (crcTable == null)
			crcTable = table();

		for (int i = 0; i < length; i++)
			value = crcTable[(value ^ data[offset + i]) & 255] ^ (value >>> 8);
	}

	public long getValue()
	{
		return ~value & 0xFFFFFFFFL;
	}

	public void reset()
	{
		value = -1;
	}
}

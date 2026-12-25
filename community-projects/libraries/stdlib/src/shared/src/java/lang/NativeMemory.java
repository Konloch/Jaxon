package java.lang;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public final class NativeMemory
{
	private static class Word extends STRUCT
	{
		public int value;
	}

	private static class ByteValue extends STRUCT
	{
		public byte value;
	}

	public static int readInt(long address)
	{
		if (MAGIC.ptrSize == 4)
			return ((Word) MAGIC.cast2Struct((int) address)).value;
		else
			return ((Word) MAGIC.cast2Struct(address)).value;
	}

	public static byte readByte(long address)
	{
		if (MAGIC.ptrSize == 4)
			return ((ByteValue) MAGIC.cast2Struct((int) address)).value;
		else
			return ((ByteValue) MAGIC.cast2Struct(address)).value;
	}
}

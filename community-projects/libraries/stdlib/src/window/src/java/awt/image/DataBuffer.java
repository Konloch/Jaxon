package java.awt.image;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public abstract class DataBuffer
{
	public static final int TYPE_INT = 3;
	int size;
	private final int offset;

	DataBuffer(int size, int offset)
	{
		this.size = size;
		this.offset = offset;
	}

	public int getDataType()
	{
		return TYPE_INT;
	}

	public int getSize()
	{
		return size;
	}

	public int getOffset()
	{
		return offset;
	}

	public int getNumBanks()
	{
		return 1;
	}

	public abstract int getElem(int index);

	public abstract void setElem(int index, int value);
}

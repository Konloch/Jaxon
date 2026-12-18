package java.awt.image;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class DataBufferInt extends DataBuffer
{
	// Leave room for the array header when converting the pixel count to bytes.
	static final int MAX_SIZE = 0x7FFFFFFF / 4 - 16;
	private final int[] data;

	public DataBufferInt(int size)
	{
		super(size, 0);

		if (size < 0 || size > MAX_SIZE)
			rte.DynamicRuntime.rtError();

		data = new int[size];
	}

	public DataBufferInt(int[] data, int size)
	{
		this(data, size, 0);
	}

	public DataBufferInt(int[] data, int size, int offset)
	{
		super(size, offset);

		if (data == null)
			rte.DynamicRuntime.rtError();

		if (size < 0 || offset < 0 || offset > data.length - size)
			rte.DynamicRuntime.rtError();

		this.data = data;
	}

	public int[] getData()
	{
		return data;
	}

	@Override
	public int getElem(int index)
	{
		if (index < 0 || index >= getSize())
			rte.DynamicRuntime.rtError();

		return data[getOffset() + index];
	}

	@Override
	public void setElem(int index, int value)
	{
		if (index < 0 || index >= getSize())
			rte.DynamicRuntime.rtError();

		data[getOffset() + index] = value;
	}
}

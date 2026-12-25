package java.awt.image;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public final class DataBufferInt extends DataBuffer
{
	// Leave room for the array header when converting the pixel count to bytes.
	static final int MAX_SIZE = 0x7FFFFFFF / 4 - 16;
	private final int[] data;

	public static int[] ensureCapacity(int[] pixels, int width, int height)
	{
		if (width <= 0 || height <= 0 || width > MAX_SIZE / height)
			throw new IllegalArgumentException("Invalid image size");

		int size = width * height;

		if (pixels == null)
			return new int[size];

		if (pixels.length >= size)
			return pixels;

		int capacity = Math.min(MAX_SIZE, pixels.length * 2);
		return new int[Math.max(size, capacity)];
	}

	public DataBufferInt(int size)
	{
		super(size, 0);

		if (size < 0 || size > MAX_SIZE)
			throw new IllegalArgumentException("Invalid pixel buffer size");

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
			throw new NullPointerException("Missing pixel buffer");

		if (size < 0 || offset < 0 || offset > data.length - size)
			throw new IllegalArgumentException("Invalid pixel buffer range");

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
			throw new IndexOutOfBoundsException("Invalid pixel index");

		return data[getOffset() + index];
	}

	@Override
	public void setElem(int index, int value)
	{
		if (index < 0 || index >= getSize())
			throw new IndexOutOfBoundsException("Invalid pixel index");

		data[getOffset() + index] = value;
	}
}

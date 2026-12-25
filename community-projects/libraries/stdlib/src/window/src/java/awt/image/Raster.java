package java.awt.image;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Raster
{
	int width, height;
	boolean resizable;
	private final DataBufferInt data;

	Raster(int width, int height, DataBufferInt data)
	{
		this.width = width;
		this.height = height;
		this.data = data;
	}

	public int getWidth()
	{
		return width;
	}

	public boolean isResizable()
	{
		return resizable;
	}

	public int getHeight()
	{
		return height;
	}

	public DataBufferInt getDataBuffer()
	{
		return data;
	}
}

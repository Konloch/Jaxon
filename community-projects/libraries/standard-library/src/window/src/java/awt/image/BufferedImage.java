package java.awt.image;

import java.awt.Graphics;
import java.awt.Image;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class BufferedImage extends Image
{
	public static final int TYPE_INT_RGB = 1;
	public static final int TYPE_INT_ARGB = 2;
	public static final int TYPE_INT_BGR = 4;

	// Packed ABGR integers expose RGBA bytes directly on little-endian hosts.
	public static final int TYPE_INT_ABGR = 14;

	private final int type;
	private final WritableRaster raster;

	public BufferedImage(int width, int height, int type)
	{
		this(width, height, type, new DataBufferInt(size(width, height, type)));
	}

	public BufferedImage(int width, int height, int type, int[] pixels, int offset)
	{
		this(width, height, type, new DataBufferInt(pixels, size(width, height, type), offset));
	}

	private BufferedImage(int width, int height, int type, DataBufferInt data)
	{
		this.type = type;
		raster = new WritableRaster(width, height, data);
	}

	private static int size(int width, int height, int type)
	{
		if (width <= 0 || height <= 0 || width > DataBufferInt.MAX_SIZE / height)
			throw new IllegalArgumentException("Invalid image size");

		if (type != TYPE_INT_RGB && type != TYPE_INT_ARGB && type != TYPE_INT_BGR && type != TYPE_INT_ABGR)
			throw new IllegalArgumentException("Unsupported image type");

		return width * height;
	}

	public int getType()
	{
		return type;
	}

	public int getWidth()
	{
		return raster.getWidth();
	}

	public int getHeight()
	{
		return raster.getHeight();
	}

	@Override
	public int getWidth(ImageObserver observer)
	{
		return getWidth();
	}

	@Override
	public int getHeight(ImageObserver observer)
	{
		return getHeight();
	}

	@Override
	public Graphics getGraphics()
	{
		return new Graphics(this);
	}

	public WritableRaster getRaster()
	{
		return raster;
	}

	private int index(int x, int y)
	{
		if (x < 0 || x >= getWidth() || y < 0 || y >= getHeight())
			throw new IndexOutOfBoundsException("Invalid pixel coordinates");

		return y * getWidth() + x;
	}

	private int channels(int color)
	{
		if (type == TYPE_INT_BGR || type == TYPE_INT_ABGR)
			return (color & 0xFF00FF00) | (color & 0xFF) << 16 | (color >> 16 & 0xFF);

		return color;
	}

	public int getRGB(int x, int y)
	{
		int color = channels(raster.getDataBuffer().getElem(index(x, y)));

		if (type == TYPE_INT_RGB || type == TYPE_INT_BGR)
			return color | 0xFF000000;

		return color;
	}

	public void setRGB(int x, int y, int color)
	{
		if (type == TYPE_INT_RGB || type == TYPE_INT_BGR)
			color &= 0xFFFFFF;

		raster.getDataBuffer().setElem(index(x, y), channels(color));
	}
}

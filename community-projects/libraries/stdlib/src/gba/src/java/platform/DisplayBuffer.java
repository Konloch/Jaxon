package java.platform;

import java.awt.Canvas;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class DisplayBuffer extends FrameBuffer
{
	private final short[] pixels;

	private DisplayBuffer(int width, int height)
	{
		super(width, height);
		pixels = new short[width * height];
	}

	// Keep the native mode 3 panel in RGB555 to save 75 KiB of EWRAM.
	static FrameBuffer allocate(int width, int height)
	{
		if (width == Handheld.WIDTH && height == Handheld.HEIGHT)
			return new DisplayBuffer(width, height);

		return FrameBuffer.wrap(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB));
	}

	private static short rgb555(int color)
	{
		return (short) ((color >> 19 & 31) | (color >> 6 & 0x3E0) | (color << 7 & 0x7C00));
	}

	@Override
	public void setRGB(int x, int y, int rgb)
	{
		if (x < 0 || x >= width || y < 0 || y >= height)
			throw new IndexOutOfBoundsException("Invalid pixel coordinates");

		pixels[y * width + x] = rgb555(rgb);
	}

	@Override
	void fill(int index, int width, int height, int rgb)
	{
		short pixel = rgb555(rgb);
		for (int row = 0; row < height; row++)
		{
			for (int col = 0; col < width; col++)
				pixels[index + col] = pixel;

			index += this.width;
		}
	}

	@Override
	public void present(Canvas canvas)
	{
		if (!canvas.isShowing())
			return;

		if (!Handheld.objects)
			Handheld.init();

		// DMA3 copies pairs of pixels directly to mode 3 VRAM.
		MAGIC.wMem32(0x040000D4, (int) MAGIC.addr(pixels[0]));
		MAGIC.wMem32(0x040000D8, Handheld.VRAM);
		MAGIC.wMem32(0x040000DC, 0x84000000 | pixels.length >> 1);
	}
}

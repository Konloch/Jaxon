package java.platform;

import java.awt.Canvas;
import java.awt.image.BufferedImage;

/**
 * Drawing surface for a canvas or an existing image.
 *
 * @author Konloch
 * @date 12/19/2026
 */
public abstract class FrameBuffer
{
	final int width, height;

	FrameBuffer(int width, int height)
	{
		this.width = width;
		this.height = height;
	}

	public static FrameBuffer create(int width, int height)
	{
		return DisplayBuffer.allocate(width, height);
	}

	public static FrameBuffer wrap(BufferedImage image)
	{
		return new FrameBufferBackend(image);
	}

	public abstract void present(Canvas canvas);

	public abstract void setRGB(int x, int y, int rgb);

	abstract void fill(int index, int width, int height, int rgb);

	public final void fillRect(int x, int y, int width, int height, int rgb)
	{
		if (width <= 0 || height <= 0 || x <= -width || y <= -height || x >= this.width || y >= this.height)
			return;

		if (x < 0)
		{
			width += x;
			x = 0;
		}

		if (y < 0)
		{
			height += y;
			y = 0;
		}

		if (width > this.width - x)
			width = this.width - x;

		if (height > this.height - y)
			height = this.height - y;

		fill(y * this.width + x, width, height, rgb);
	}
}

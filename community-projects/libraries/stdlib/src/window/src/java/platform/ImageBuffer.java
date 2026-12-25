package java.platform;

import java.awt.Canvas;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * @author Konloch
 * @date 12/19/2026
 */
abstract class ImageBuffer extends FrameBuffer
{
	private final BufferedImage image;
	private final int[] pixels;
	private final int offset, type;

	ImageBuffer(BufferedImage image)
	{
		super(image.getWidth(), image.getHeight());
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		this.image = image;
		pixels = buffer.getData();
		offset = buffer.getOffset();
		type = image.getType();

		if (image.getRaster().isResizable())
			layout = image.getRaster();
	}

	@Override
	public void present(Canvas canvas)
	{
		canvas.present(image);
	}

	@Override
	public void setRGB(int x, int y, int rgb)
	{
		image.setRGB(x, y, rgb);
	}

	abstract void fill(int[] pixels, int index, int stride, int width, int height, int rgb);

	@Override
	void fill(int index, int width, int height, int rgb)
	{
		if (type == BufferedImage.TYPE_INT_BGR || type == BufferedImage.TYPE_INT_ABGR)
			rgb = (rgb & 0xFF00FF00) | (rgb & 255) << 16 | (rgb >> 16 & 255);

		if (type == BufferedImage.TYPE_INT_RGB || type == BufferedImage.TYPE_INT_BGR)
			rgb &= 0xFFFFFF;

		index += offset;

		if (width == 1 && height == 1)
			pixels[index] = rgb;
		else
			fill(pixels, index, this.width, width, height, rgb);
	}
}

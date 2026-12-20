package java.platform;

import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class FrameBufferBackend extends ImageBuffer
{
	FrameBufferBackend(BufferedImage image)
	{
		super(image);
	}

	@Override
	void fill(int[] pixels, int index, int stride, int width, int height, int rgb)
	{
		if (width == stride)
			Handheld.fillRGB(MAGIC.addr(pixels[index]), stride, width * height, 1, rgb);
		else
			Handheld.fillRGB(MAGIC.addr(pixels[index]), stride, width, height, rgb);
	}
}

package java.platform;

import java.awt.image.BufferedImage;

import ps1.Video;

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
			Video.fillWords(MAGIC.addr(pixels[index]), stride * 4, width * height, 1, rgb);
		else
			Video.fillWords(MAGIC.addr(pixels[index]), stride * 4, width, height, rgb);
	}
}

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
		for (int row = 0; row < height; row++)
		{
			for (int col = 0; col < width; col++)
				pixels[index + col] = rgb;

			index += stride;
		}
	}
}

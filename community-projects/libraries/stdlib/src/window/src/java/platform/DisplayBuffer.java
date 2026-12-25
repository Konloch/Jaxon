package java.platform;

import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class DisplayBuffer
{
	static FrameBuffer allocate(int width, int height)
	{
		return FrameBuffer.wrap(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB));
	}
}

package java.platform;

import java.awt.Canvas;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class GameBuffer extends BufferedImage
{
	private final FrameBuffer buffer;

	GameBuffer(int width, int height)
	{
		super(width, height, BufferedImage.TYPE_INT_ARGB);
		buffer = FrameBuffer.wrap(this);
	}

	void fill(int start, int top, int end, int bottom, int color)
	{
		buffer.fillRect(start, top, end - start, bottom - top, color);
	}

	void present(Canvas canvas)
	{
		canvas.present(this);
	}
}

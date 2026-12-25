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

	// Track the range of logical rows written since the last presentation.
	private int first, last;

	GameBuffer(int width, int height)
	{
		super(width, height, BufferedImage.TYPE_INT_ARGB);
		buffer = FrameBuffer.wrap(this);
		last = height;
	}

	void fill(int start, int top, int end, int bottom, int color)
	{
		if (top < first)
			first = top;

		if (bottom > last)
			last = bottom;

		buffer.fillRect(start, top, end - start, bottom - top, color);
	}

	void present(Canvas canvas)
	{
		if (!canvas.isShowing())
			return;

		Screen.present(this, first, last);
		first = getHeight();
		last = 0;
	}
}

package java.platform;

import java.awt.Canvas;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class GameBuffer
{
	private final FrameBuffer buffer;

	GameBuffer(int width, int height)
	{
		buffer = AwtRenderer.allocate(width, height);
	}

	int getWidth()
	{
		return buffer.width;
	}

	int getHeight()
	{
		return buffer.height;
	}

	void fill(int start, int top, int end, int bottom, int color)
	{
		buffer.fillRect(start, top, end - start, bottom - top, color);
	}

	void present(Canvas canvas)
	{
		buffer.present(canvas);
	}
}

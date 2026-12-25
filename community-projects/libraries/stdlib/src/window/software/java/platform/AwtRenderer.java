package java.platform;

import java.awt.image.BufferedImage;
import java.awt.image.DrawingSurface;

/**
 * Default drawing surface when a project supplies no renderer.
 *
 * @author Konloch
 * @date 12/22/2026
 */
public final class AwtRenderer
{
	public static boolean open(int width, int height)
	{
		return false;
	}

	public static void close()
	{
	}

	public static void software()
	{
	}

	public static FrameBuffer allocate(int width, int height)
	{
		return DisplayBuffer.allocate(width, height);
	}

	public static FrameBuffer wrap(DrawingSurface surface, FrameBuffer previous)
	{
		return surface.buffer;
	}

	public static boolean image(FrameBuffer buffer, BufferedImage source, int x, int y)
	{
		return false;
	}

	public static void pixels(FrameBuffer buffer)
	{
	}

	public static boolean render(FrameBuffer buffer)
	{
		return false;
	}
}

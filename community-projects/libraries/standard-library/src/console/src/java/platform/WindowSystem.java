package java.platform;

import java.awt.Frame;
import java.awt.image.BufferedImage;

/**
 * Routes the active frame to the console display.
 *
 * @author Konloch
 * @date 12/19/2026
 */
public final class WindowSystem
{
	public static final int IMAGE_TYPE = BufferedImage.TYPE_INT_ARGB;
	public static final boolean HAS_KEYBOARD = false, RETAINS_FRAME = Screen.RETAINS_FRAME;
	static final boolean HAS_POINTER = Screen.HAS_POINTER;

	private static Frame frame;

	public static boolean isOpen()
	{
		return frame != null;
	}

	public static void open(Frame window, String title, int width, int height)
	{
		if (window == null || width <= 0 || height <= 0)
			throw new IllegalArgumentException("Invalid window");

		if (frame != null)
			throw new IllegalStateException("A window is already open");

		Screen.open(width, height);
		frame = window;
	}

	public static void close()
	{
		if (frame == null)
			return;

		frame = null;
		Screen.close();
	}

	public static void setTitle(String title)
	{
		// The frame owns the title. Console displays have no title bar.
	}

	public static void resize(int width, int height)
	{
		// Frame resizes the logical canvas on a fixed display.
		if (width <= 0 || height <= 0)
			throw new IllegalArgumentException("Invalid window size");
	}

	public static void setPointerLock(boolean lock)
	{
		// Console input uses buttons and absolute pointer coordinates.
	}

	public static void present(BufferedImage image)
	{
		if (frame != null)
			Screen.present(image);
	}

	public static void run()
	{
		if (frame != null)
			Screen.run(frame);
	}
}

package java.platform;

import java.awt.Frame;

/**
 * Routes events and drawing calls for the active frame.
 *
 * @author Konloch
 * @date 12/17/2026
 */
public class WindowSystem
{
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

		// Opening a window can deliver focus and size events synchronously.
		boolean opened = false;
		frame = window;

		try
		{
			WindowBackend.open(title == null ? "" : title, width, height);
			opened = true;
		}
		finally
		{
			if (!opened && frame == window)
				frame = null;
		}
	}

	public static void close()
	{
		if (frame == null)
			return;

		frame = null;
		WindowBackend.close();
	}

	public static void setTitle(String title)
	{
		if (frame != null)
			WindowBackend.setTitle(title == null ? "" : title);
	}

	public static void resize(int width, int height)
	{
		if (width <= 0 || height <= 0)
			throw new IllegalArgumentException("Invalid window size");

		if (frame != null)
			WindowBackend.resize(width, height);
	}

	public static void setPointerLock(boolean lock)
	{
		if (frame != null)
			WindowBackend.setPointerLock(lock);
	}

	// Pixels are packed as 0xAABBGGRR. The offset is measured in pixels.
	public static void present(int[] pixels, int offset, int width, int height)
	{
		if (pixels == null || offset < 0 || width <= 0 || height <= 0 || height > (pixels.length - offset) / width)
			throw new IndexOutOfBoundsException("Invalid framebuffer");

		if (frame != null)
			WindowBackend.present(pixels, offset, width, height);
	}

	public static void run()
	{
		if (frame != null)
			WindowBackend.run();
	}

	public static void dispatchFrame()
	{
		if (frame != null)
			frame.dispatchFrame();
	}

	public static void dispatchKey(int id, int code, int character, int modifiers)
	{
		if (frame != null)
			frame.dispatchKey(id, code, character, modifiers);
	}

	public static void dispatchMouse(int id, int x, int y, int button, int modifiers)
	{
		if (frame != null)
			frame.dispatchMouse(id, x, y, button, modifiers);
	}

	public static void dispatchMouse(int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		if (frame != null)
			frame.dispatchMouse(id, x, y, button, modifiers, dx, dy);
	}

	public static void dispatchResize(int width, int height)
	{
		if (frame != null && width > 0 && height > 0)
			frame.dispatchResize(width, height);
	}

	public static void dispatchFocus(boolean focused)
	{
		if (frame != null)
			frame.dispatchFocus(focused);
	}

	public static void dispatchClose()
	{
		if (frame != null)
			frame.dispatchClose();
	}
}

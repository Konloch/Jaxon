package java.platform;

import java.awt.Frame;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * Routes events and drawing calls for the active frame.
 *
 * @author Konloch
 * @date 12/17/2026
 */
public class WindowSystem
{
	public static final int IMAGE_TYPE = BufferedImage.TYPE_INT_ABGR;
	public static final boolean HAS_KEYBOARD = true, RETAINS_FRAME = false;
	static final boolean HAS_POINTER = true;

	private static Frame frame;
	private static int[] converted;

	static Frame frame()
	{
		return frame;
	}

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

		AwtRenderer.close();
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

	public static void setKeyboardVisible(boolean visible)
	{
		if (frame != null)
			WindowBackend.setKeyboardVisible(visible);
	}

	public static void setPointerLock(boolean lock)
	{
		if (frame != null)
			WindowBackend.setPointerLock(lock);
	}

	public static void present(BufferedImage image)
	{
		if (frame == null)
			return;

		AwtRenderer.software();
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int type = image.getType();

		if (type == BufferedImage.TYPE_INT_ABGR)
		{
			present(pixels, offset, image.getWidth(), image.getHeight());
			return;
		}

		// Every pixel is replaced before presenting, even after reopening the window.
		converted = DataBufferInt.ensureCapacity(converted, image.getWidth(), image.getHeight());

		int count = buffer.getSize();
		int alpha = type == BufferedImage.TYPE_INT_ARGB ? 0 : 0xFF000000;
		for (int i = 0; i < count; i++)
		{
			int color = pixels[offset + i] | alpha;
			if (type != BufferedImage.TYPE_INT_BGR)
				color = (color & 0xFF00FF00) | (color & 255) << 16 | (color >> 16 & 255);

			converted[i] = color;
		}

		present(converted, 0, image.getWidth(), image.getHeight());
	}

	// Pixels are packed as 0xAABBGGRR. The offset is measured in pixels.
	private static void present(int[] pixels, int offset, int width, int height)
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

	static void dispatchFrame()
	{
		if (frame != null)
			frame.dispatchFrame();
	}

	static boolean dispatchKey(int id, int code, int character, int modifiers)
	{
		return frame != null && frame.dispatchKey(id, code, character, modifiers);
	}

	static boolean dispatchWheel(int x, int y, int steps)
	{
		return frame != null && frame.dispatchWheel(x, y, steps);
	}

	static boolean dispatchWheel(int x, int y, int delta, int modifiers)
	{
		return frame != null && frame.dispatchWheel(x, y, delta, modifiers);
	}

	static void dispatchTouch(int id, int pointerId, int x, int y)
	{
		if (frame != null)
			frame.dispatchTouch(id, pointerId, x, y);
	}

	static void cancelTouches()
	{
		if (frame != null)
			frame.cancelTouches();
	}

	static void dispatchMouse(int id, int x, int y, int button, int modifiers)
	{
		if (frame != null)
			frame.dispatchMouse(id, x, y, button, modifiers);
	}

	static void dispatchMouse(int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		if (frame != null)
			frame.dispatchMouse(id, x, y, button, modifiers, dx, dy);
	}

	static void dispatchResize(int width, int height)
	{
		if (frame != null && width > 0 && height > 0)
			frame.dispatchResize(width, height);
	}

	static void dispatchFocus(boolean focused)
	{
		if (frame != null)
			frame.dispatchFocus(focused);
	}

	static void dispatchClose()
	{
		if (frame != null)
			frame.dispatchClose();
	}
}

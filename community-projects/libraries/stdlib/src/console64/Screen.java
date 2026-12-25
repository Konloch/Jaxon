package java.platform;

import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = false, RETAINS_FRAME = false;
	private static boolean opened;

	@Link
	private static native int consoleInput();

	@Link
	private static native void consolePresent(long pixels, int width, int height, int bgr);

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		opened = true;
	}

	public static void close()
	{
		opened = false;
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0;
		while (frame.isVisible())
		{
			int keys = consoleInput();
			if ((keys & 32) != 0)
				break;

			button(frame, previous, keys, 1, KeyEvent.VK_UP);
			button(frame, previous, keys, 2, KeyEvent.VK_DOWN);
			button(frame, previous, keys, 4, KeyEvent.VK_LEFT);
			button(frame, previous, keys, 8, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, 16, KeyEvent.VK_SPACE);
			button(frame, previous, keys, 64, KeyEvent.VK_ESCAPE);
			previous = keys;

			if (frame.isVisible())
				frame.dispatchFrame();
		}

		if (frame.isVisible())
			frame.dispatchClose();
	}

	private static void button(Frame frame, int previous, int keys, int mask, int code)
	{
		boolean pressed = (keys & mask) != 0;
		if (pressed != ((previous & mask) != 0))
			frame.dispatchKey(pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, 0);
	}

	public static void present(BufferedImage image)
	{
		if (!opened)
			return;

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		boolean rgb = image.getType() == BufferedImage.TYPE_INT_ARGB || image.getType() == BufferedImage.TYPE_INT_RGB;
		consolePresent(MAGIC.addr(pixels[buffer.getOffset()]), image.getWidth(), image.getHeight(), rgb ? 0 : 1);
	}
}

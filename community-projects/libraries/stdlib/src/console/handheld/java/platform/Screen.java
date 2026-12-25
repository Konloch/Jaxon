package java.platform;

import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = Handheld.TOUCH != 0, RETAINS_FRAME = true;

	private static boolean stacked;

	public static void open(int width, int height)
	{
		stacked = Handheld.CANVAS_HEIGHT > Handheld.HEIGHT && height > width;

		if (stacked)
			Handheld.initCanvas();
		else
			Handheld.init();
	}

	public static void close()
	{
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0, lastX = 0, lastY = 0;
		while (frame.isVisible())
		{
			int keys = Handheld.readKeys();
			button(frame, previous, keys, Handheld.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Handheld.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, 64, KeyEvent.VK_UP);
			button(frame, previous, keys, 128, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Handheld.ACTION, KeyEvent.VK_SPACE);
			button(frame, previous, keys, 2, KeyEvent.VK_ESCAPE);

			if (stacked && (keys & Handheld.TOUCH) != 0)
			{
				int x = Handheld.pointerX() * frame.getWidth() / Handheld.WIDTH;
				int y = Handheld.pointerY() * frame.getHeight() / Handheld.CANVAS_HEIGHT;

				if ((previous & Handheld.TOUCH) == 0)
					frame.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
				else if (x != lastX || y != lastY)
					frame.dispatchMouse(MouseEvent.MOUSE_DRAGGED, x, y, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK, x - lastX, y - lastY);

				lastX = x;
				lastY = y;
			}
			else if (stacked && (previous & Handheld.TOUCH) != 0)
				frame.dispatchMouse(MouseEvent.MOUSE_RELEASED, lastX, lastY, MouseEvent.BUTTON1, 0);

			previous = keys;
			frame.dispatchFrame();
		}
	}

	private static void button(Frame frame, int previous, int keys, int mask, int code)
	{
		boolean pressed = (keys & mask) != 0;
		if (pressed != ((previous & mask) != 0))
			frame.dispatchKey(pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, 0);
	}

	public static void present(BufferedImage image)
	{
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int type = image.getType();

		int width = image.getWidth(), height = image.getHeight();
		boolean bgr = type == BufferedImage.TYPE_INT_ABGR || type == BufferedImage.TYPE_INT_BGR;

		if (!stacked && width == Handheld.WIDTH && height == Handheld.HEIGHT && !bgr)
		{
			Handheld.presentRGB(MAGIC.addr(pixels[offset]));
			return;
		}

		Handheld.presentScaled(pixels, offset, width, height, bgr, stacked);
	}
}

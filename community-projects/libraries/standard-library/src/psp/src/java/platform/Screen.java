package java.platform;

import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import psp.Input;
import psp.Kernel;
import psp.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Screen
{
	private static final int[] columns = new int[Video.WIDTH];
	private static int sourceWidth;
	private static boolean opened, presented;

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		Video.init();
		Input.init();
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
			int keys = Input.readKeys();
			if ((keys & Input.SELECT) != 0)
			{
				frame.dispatchClose();
				Kernel.exit();
				return;
			}

			button(frame, previous, keys, Input.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Input.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, Input.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, Input.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Input.CROSS | Input.START, KeyEvent.VK_SPACE);
			button(frame, previous, keys, Input.CIRCLE, KeyEvent.VK_ESCAPE);
			previous = keys;

			presented = false;
			if (frame.isVisible())
				frame.dispatchFrame();

			if (!presented)
				Video.waitForVBlank();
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
		if (!opened)
			return;

		int width = image.getWidth(), height = image.getHeight();
		if (width != sourceWidth)
		{
			for (int x = 0; x < Video.WIDTH; x++)
				columns[x] = x * width / Video.WIDTH;

			sourceWidth = width;
		}

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int type = image.getType();
		boolean rgb = type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB;

		// The PSP reads 512 pixels per line with the red channel in the low byte.
		int dest = Video.backBuffer();
		for (int y = 0; y < Video.HEIGHT; y++)
		{
			int row = offset + y * height / Video.HEIGHT * width;
			for (int x = 0; x < Video.WIDTH; x++)
			{
				int color = pixels[row + columns[x]];
				if (rgb)
					color = (color & 0xFF00FF00) | (color & 255) << 16 | (color >> 16 & 255);

				MAGIC.wMem32(dest + x * 4, color);
			}

			dest += Video.STRIDE * 4;
		}

		Video.swap();
		presented = true;
	}
}

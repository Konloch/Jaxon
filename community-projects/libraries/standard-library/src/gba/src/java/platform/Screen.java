package java.platform;

import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Screen
{
	public static void open(int width, int height)
	{
		Handheld.init();
	}

	public static void close()
	{
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0;
		while (frame.isVisible())
		{
			int keys = Handheld.readKeys();
			button(frame, previous, keys, Handheld.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Handheld.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, 64, KeyEvent.VK_UP);
			button(frame, previous, keys, 128, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Handheld.ACTION, KeyEvent.VK_SPACE);
			button(frame, previous, keys, 2, KeyEvent.VK_ESCAPE);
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

		if (width == Handheld.WIDTH && height == Handheld.HEIGHT && !bgr)
		{
			Handheld.presentRGB(MAGIC.addr(pixels[offset]));
			return;
		}

		int dest = Handheld.VRAM;
		for (int y = 0; y < Handheld.HEIGHT; y++)
		{
			int row = offset + y * height / Handheld.HEIGHT * width;
			for (int x = 0; x < Handheld.WIDTH; x++)
			{
				int color = pixels[row + x * width / Handheld.WIDTH];

				if (bgr)
					color = (color & 0xFF00) | (color & 255) << 16 | (color >> 16 & 255);

				int rgb = (color >> 19 & 31) | (color >> 6 & 0x3E0) | (color << 7 & 0x7C00);
				MAGIC.wMem16(dest, (short) rgb);
				dest += 2;
			}
		}
	}
}

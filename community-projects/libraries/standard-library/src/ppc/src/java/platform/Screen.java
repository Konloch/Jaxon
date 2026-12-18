package java.platform;

import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import ogc.Input;
import ogc.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Screen
{
	private static boolean opened;
	private static int[] columns;
	private static int sourceWidth;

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
		if (!opened)
			return;

		Input.close();
		opened = false;
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0;
		while (frame.isVisible())
		{
			int keys = Input.read();
			if ((keys & Input.Z) != 0)
				break;

			button(frame, previous, keys, Input.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Input.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, Input.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, Input.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Input.A | Input.START, KeyEvent.VK_SPACE);
			button(frame, previous, keys, Input.B, KeyEvent.VK_ESCAPE);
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

	// One big-endian XFB word contains Y0, Cb, Y1, Cr. Average the chroma of each pair.
	private static int pair(int first, int second)
	{
		int r = first >> 16 & 255, g = first >> 8 & 255, b = first & 255;
		int r2 = second >> 16 & 255, g2 = second >> 8 & 255, b2 = second & 255;
		int y = 16 + ((66 * r + 129 * g + 25 * b + 128) >> 8);
		int y2 = 16 + ((66 * r2 + 129 * g2 + 25 * b2 + 128) >> 8);

		r += r2;
		g += g2;
		b += b2;
		int cb = 128 + ((112 * b - 38 * r - 74 * g + 256) >> 9);
		int cr = 128 + ((112 * r - 94 * g - 18 * b + 256) >> 9);
		return y << 24 | cb << 16 | y2 << 8 | cr;
	}

	public static void present(BufferedImage image)
	{
		if (!opened)
			return;

		int width = Video.getWidth(), height = Video.getHeight();
		int stride = Video.getStride(), dest = Video.getBackBuffer();
		int imageWidth = image.getWidth(), imageHeight = image.getHeight();
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		boolean rgb = image.getType() == BufferedImage.TYPE_INT_ARGB || image.getType() == BufferedImage.TYPE_INT_RGB;

		if (columns == null)
			columns = new int[width];

		if (sourceWidth != imageWidth)
		{
			for (int x = 0; x < width; x++)
				columns[x] = x * imageWidth / width;

			sourceWidth = imageWidth;
		}

		int last = 0, previous = 0, packed = 0x10801080;
		for (int y = 0; y < height; y++)
		{
			int line = y * imageHeight / height;
			int row = offset + line * imageWidth;
			for (int x = 0; x < width; x += 2)
			{
				int first, second;
				if (rgb)
				{
					first = pixels[row + columns[x]];
					second = pixels[row + columns[x + 1]];
				}
				else
				{
					first = image.getRGB(columns[x], line);
					second = image.getRGB(columns[x + 1], line);
				}

				if (first != last || second != previous)
				{
					packed = pair(first, second);
					last = first;
					previous = second;
				}

				MAGIC.wMem32(dest + x * 2, packed);
			}

			dest += stride;
		}

		Video.swap();
	}
}

package java.platform;

import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import n64.Input;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Screen
{
	static final int WIDTH = 320, HEIGHT = 240;
	private static final int DEPTH_32_BPP = 1, GAMMA_NONE = 0, FILTERS_RESAMPLE = 1;
	private static final int[] columns = new int[WIDTH];
	private static int sourceWidth;
	private static boolean opened;

	// The first o64 argument packs the width and height of resolution_t.
	@Link
	private static native void display_init(long size, int interlaced, int depth, int buffers, int gamma, int filters);

	@Link
	private static native int display_get();

	@Link
	private static native void display_show(int surface);

	@Link
	private static native void display_close();

	@Link
	private static native int memcpy(int dest, int source, int size);

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		display_init((long) WIDTH << 32 | HEIGHT, 0, DEPTH_32_BPP, 2, GAMMA_NONE, FILTERS_RESAMPLE);
		Input.init();
		opened = true;
	}

	public static void close()
	{
		if (!opened)
			return;

		Input.close();
		display_close();
		opened = false;
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0;
		while (frame.isVisible())
		{
			Input.update();
			int keys = Input.held();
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
	}

	private static void button(Frame frame, int previous, int keys, int mask, int code)
	{
		boolean pressed = (keys & mask) != 0;
		if (pressed != ((previous & mask) != 0))
			frame.dispatchKey(pressed ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, 0);
	}

	static void present(int source)
	{
		int surface = display_get();
		int dest = MAGIC.rMem32(surface + 8);
		memcpy(dest, source, WIDTH * HEIGHT * 4);
		display_show(surface);
	}

	public static void present(BufferedImage image)
	{
		if (!opened)
			return;

		int width = image.getWidth(), height = image.getHeight();

		if (sourceWidth != width)
		{
			sourceWidth = width;
			for (int x = 0; x < WIDTH; x++)
				columns[x] = x * width / WIDTH;
		}

		int surface = display_get();
		int dest = MAGIC.rMem32(surface + 8);
		int stride = MAGIC.rMem16(surface + 6) & 0xFFFF;
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		boolean rgb = image.getType() == BufferedImage.TYPE_INT_ARGB || image.getType() == BufferedImage.TYPE_INT_RGB;

		for (int y = 0; y < HEIGHT; y++)
		{
			int row = y * height / HEIGHT;

			if (rgb)
			{
				// The VI expects RGBA in big-endian memory. Make every displayed pixel opaque.
				int start = buffer.getOffset() + row * width;
				for (int x = 0; x < WIDTH; x++)
					MAGIC.wMem32(dest + x * 4, pixels[start + columns[x]] << 8 | 255);
			}
			else
			{
				for (int x = 0; x < WIDTH; x++)
					MAGIC.wMem32(dest + x * 4, image.getRGB(columns[x], row) << 8 | 255);
			}

			dest += stride;
		}

		display_show(surface);
	}
}

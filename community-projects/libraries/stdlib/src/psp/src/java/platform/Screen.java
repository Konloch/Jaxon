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
final class Screen
{
	static final boolean HAS_POINTER = false, RETAINS_FRAME = false;

	private static final int[] columns = new int[Video.WIDTH];
	private static int sourceWidth;
	private static BufferedImage previousImage;
	private static int previousTop, previousBottom;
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
		previousImage = null;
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

	// Exchange the low and high color bytes for RGB sources. A zero mask keeps BGR unchanged.
	private static void convert(int source, int map, int dest, int mask)
	{
		MAGIC.inline32(0x8FC80014); //lw t0,20(fp)
		MAGIC.inline32(0x8FC90010); //lw t1,16(fp)
		MAGIC.inline32(0x8FCA000C); //lw t2,12(fp)
		MAGIC.inline32(0x8FCB0008); //lw t3,8(fp)
		MAGIC.inline32(0x252C0780); //addiu t4,t1,480*4

		// pixel:
		MAGIC.inline32(0x8D2D0000); //lw t5,0(t1)
		MAGIC.inline32(0x25290004); //addiu t1,t1,4
		MAGIC.inline32(0x010D6821); //addu t5,t0,t5
		MAGIC.inline32(0x8DAD0000); //lw t5,0(t5)
		MAGIC.inline32(0x254A0004); //addiu t2,t2,4
		MAGIC.inline32(0x000D7402); //srl t6,t5,16
		MAGIC.inline32(0x01CD7026); //xor t6,t6,t5
		MAGIC.inline32(0x01CB7024); //and t6,t6,t3
		MAGIC.inline32(0x01AE6826); //xor t5,t5,t6
		MAGIC.inline32(0x000E7400); //sll t6,t6,16
		MAGIC.inline32(0x01AE6826); //xor t5,t5,t6
		MAGIC.inline32(0x152CFFF4); //bne t1,t4,pixel
		MAGIC.inline32(0xAD4DFFFC); //sw t5,-4(t2)
	}

	public static void present(BufferedImage image)
	{
		if (opened)
			present(image, 0, image.getHeight());
	}

	static void present(BufferedImage image, int top, int bottom)
	{
		if (!opened)
			return;

		int width = image.getWidth(), height = image.getHeight();

		if (previousImage != image)
		{
			previousImage = image;
			top = 0;
			bottom = height;
			previousTop = top;
			previousBottom = bottom;
		}
		else if (top >= bottom)
			return;

		// The back page also needs the rows drawn on the last swap.
		int first = Math.min(top, previousTop);
		int end = Math.max(bottom, previousBottom);
		previousTop = top;
		previousBottom = bottom;

		if (width > 0x7FFFFFFF / Video.WIDTH || height > 0x7FFFFFFF / (Video.HEIGHT + 1))
			rte.DynamicRuntime.rtError();

		if (width != sourceWidth)
		{
			for (int x = 0; x < Video.WIDTH; x++)
				columns[x] = x * width / Video.WIDTH * 4;

			sourceWidth = width;
		}

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int type = image.getType();
		int mask = type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB ? 255 : 0;

		// Invert nearest-neighbor sampling and skip the PSP's 32 padding pixels per line.
		first = (first * Video.HEIGHT - 1 + height) / height;
		end = (end * Video.HEIGHT - 1 + height) / height;
		int dest = Video.backBuffer() + first * Video.STRIDE * 4;
		int map = MAGIC.addr(columns[0]);
		for (int y = first; y < end; y++)
		{
			int row = offset + y * height / Video.HEIGHT * width;
			convert(MAGIC.addr(pixels[row]), map, dest, mask);
			dest += Video.STRIDE * 4;
		}

		Video.swap();
		presented = true;
	}
}

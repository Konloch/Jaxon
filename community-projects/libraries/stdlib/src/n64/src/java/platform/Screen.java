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
final class Screen
{
	static final boolean HAS_POINTER = false, RETAINS_FRAME = true;

	static final int WIDTH = 320, HEIGHT = 240;
	private static final int DEPTH_32_BPP = 1, GAMMA_NONE = 0, FILTERS_RESAMPLE = 1;
	private static final int[] columns = new int[WIDTH];
	private static final int ALL_BANDS = (1 << (HEIGHT / 8)) - 1, BAND_BYTES = WIDTH * 8 * 4;
	private static int firstBuffer, firstDirty, secondDirty;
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
		firstBuffer = 0;
		firstDirty = secondDirty = ALL_BANDS;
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

	static void present(int source, int dirty)
	{
		int surface = display_get();
		int dest = MAGIC.rMem32(surface + 8);

		// Each display buffer needs all changes since it was last presented.
		if (firstBuffer == 0)
			firstBuffer = dest;

		if (dest == firstBuffer)
		{
			secondDirty |= dirty;
			dirty |= firstDirty;
			firstDirty = 0;
		}
		else
		{
			firstDirty |= dirty;
			dirty |= secondDirty;
			secondDirty = 0;
		}

		int offset = 0;
		while (dirty != 0)
		{
			while ((dirty & 1) == 0)
			{
				offset += BAND_BYTES;
				dirty >>>= 1;
			}

			int start = offset;
			while ((dirty & 1) != 0)
			{
				offset += BAND_BYTES;
				dirty >>>= 1;
			}

			memcpy(dest + start, source + start, offset - start);
		}

		display_show(surface);
	}

	// The VR4300 Java frame stores arguments in reverse order in eight-byte slots.
	// Each map entry is a byte offset. Shift ARGB into the VI's opaque RGBA format.
	private static void convert(int source, int map, int dest)
	{
		MAGIC.inline32(0x8FC80008); //lw t0,8(fp)
		MAGIC.inline32(0x8FC90010); //lw t1,16(fp)
		MAGIC.inline32(0x8FCA0018); //lw t2,24(fp)
		MAGIC.inline32(0x252B0500); //addiu t3,t1,320*4

		// next:
		MAGIC.inline32(0x8D2C0000); //lw t4,0(t1)
		MAGIC.inline32(0x25290004); //addiu t1,t1,4
		MAGIC.inline32(0x014C6021); //addu t4,t2,t4
		MAGIC.inline32(0x8D8C0000); //lw t4,0(t4)
		MAGIC.inline32(0x25080004); //addiu t0,t0,4
		MAGIC.inline32(0x000C6200); //sll t4,t4,8
		MAGIC.inline32(0x358C00FF); //ori t4,t4,255
		MAGIC.inline32(0x152BFFF8); //bne t1,t3,next
		MAGIC.inline32(0xAD0CFFFC); //sw t4,-4(t0)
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
				columns[x] = x * width / WIDTH * 4;
		}

		int surface = display_get();
		int dest = MAGIC.rMem32(surface + 8);
		int stride = MAGIC.rMem16(surface + 6) & 0xFFFF;
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset(), map = MAGIC.addr(columns[0]);
		boolean rgb = image.getType() == BufferedImage.TYPE_INT_ARGB || image.getType() == BufferedImage.TYPE_INT_RGB;

		int previous = -1;
		for (int y = 0; y < HEIGHT; y++)
		{
			int row = y * height / HEIGHT;

			if (row == previous)
				memcpy(dest, dest - stride, WIDTH * 4);
			else if (rgb)
				convert(MAGIC.addr(pixels[offset + row * width]), map, dest);
			else
			{
				for (int x = 0; x < WIDTH; x++)
					MAGIC.wMem32(dest + x * 4, image.getRGB(columns[x] >> 2, row) << 8 | 255);
			}

			previous = row;
			dest += stride;
		}

		display_show(surface);
	}
}

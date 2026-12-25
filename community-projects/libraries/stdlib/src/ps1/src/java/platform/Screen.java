package java.platform;

import java.awt.Frame;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import ps1.Input;
import ps1.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = false, RETAINS_FRAME = true;

	private static final int[] columns = new int[Video.WIDTH];
	private static int sourceWidth;
	private static boolean opened, presented;

	@Link
	private static native int memcpy(int dest, int source, int bytes);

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
		Video.close();
		opened = false;
	}

	public static void run(Frame frame)
	{
		frame.dispatchFocus(true);

		int previous = 0;
		while (frame.isVisible())
		{
			int keys = Input.held();
			if ((keys & Input.SELECT) != 0)
			{
				frame.dispatchClose();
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

			if (frame.isVisible() && !presented)
				Video.VSync(0);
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
				columns[x] = x * width / Video.WIDTH * 4;

			sourceWidth = width;
		}

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int type = image.getType();
		boolean rgb = type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB;
		int map = MAGIC.addr(columns[0]);
		int dest = Video.buffer(), previous = -1;
		for (int y = 0; y < Video.HEIGHT; y++)
		{
			int row = offset + y * height / Video.HEIGHT * width;

			if (row == previous)
				memcpy(dest, dest - Video.WIDTH * 2, Video.WIDTH * 2);
			else
				convert(dest, MAGIC.addr(pixels[row]), map, rgb ? 19 : 3, rgb ? 3 : 19);

			previous = row;
			dest += Video.WIDTH * 2;
		}

		Video.swap();
		presented = true;
	}

	// Convert one 320-pixel scanline to RGB555. Map entries are byte offsets.
	// a0 and a1 cache the last source pixel and its converted value respectively.
	private static void convert(int dest, int source, int map, int redShift, int blueShift)
	{
		MAGIC.inline32(0x8FC80018); //lw t0,24(fp)
		MAGIC.inline32(0x8FC90014); //lw t1,20(fp)
		MAGIC.inline32(0x8FCA0010); //lw t2,16(fp)
		MAGIC.inline32(0x8FCB000C); //lw t3,12(fp)
		MAGIC.inline32(0x8FCC0008); //lw t4,8(fp)
		MAGIC.inline32(0x00002021); //addu a0,zero,zero
		MAGIC.inline32(0x00002821); //addu a1,zero,zero
		MAGIC.inline32(0x250D0280); //addiu t5,t0,640

		// pixel:
		MAGIC.inline32(0x8D4E0000); //lw t6,0(t2)
		MAGIC.inline32(0x254A0004); //addiu t2,t2,4
		MAGIC.inline32(0x01C97021); //addu t6,t6,t1
		MAGIC.inline32(0x8DCF0000); //lw t7,0(t6)
		MAGIC.inline32(0x25080002); //addiu t0,t0,2
		MAGIC.inline32(0x11E4000A); //beq t7,a0,store
		MAGIC.inline32(0x000F3182); //srl a2,t7,6
		MAGIC.inline32(0x01E02021); //addu a0,t7,zero
		MAGIC.inline32(0x016F2806); //srlv a1,t7,t3
		MAGIC.inline32(0x30A5001F); //andi a1,a1,31
		MAGIC.inline32(0x30C603E0); //andi a2,a2,0x3e0
		MAGIC.inline32(0x00A62825); //or a1,a1,a2
		MAGIC.inline32(0x018F3806); //srlv a3,t7,t4
		MAGIC.inline32(0x30E7001F); //andi a3,a3,31
		MAGIC.inline32(0x00073A80); //sll a3,a3,10
		MAGIC.inline32(0x00A72825); //or a1,a1,a3

		// store:
		MAGIC.inline32(0x150DFFEF); //bne t0,t5,pixel
		MAGIC.inline32(0xA505FFFE); //sh a1,-2(t0)
	}
}

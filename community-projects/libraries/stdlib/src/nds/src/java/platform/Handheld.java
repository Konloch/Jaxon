package java.platform;

import nds.Input;
import nds.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Handheld
{
	public static final int WIDTH = Video.WIDTH, HEIGHT = Video.HEIGHT, VRAM = Video.VRAM;
	public static final int CANVAS_HEIGHT = HEIGHT * 2;
	public static final int TOUCH = Input.TOUCH;
	public static final int LEFT = Input.LEFT, RIGHT = Input.RIGHT, ACTION = Input.A | Input.START;
	private static int[] columns;
	private static int sourceWidth;

	@Link
	private static native void armCopyMem32(int dest, int source, int size);

	public static void init()
	{
		Video.init();
	}

	public static void initCanvas()
	{
		Video.initStacked();
	}

	public static int readKeys()
	{
		Video.waitForVBlank();
		Input.scanKeys();
		int keys = Input.keysHeld() & ~TOUCH;
		return Input.readTouch() ? keys | TOUCH : keys;
	}

	public static int pointerX()
	{
		return Input.touchX();
	}

	public static int pointerY()
	{
		return HEIGHT + Input.touchY();
	}

	public static int rowAddress(int y)
	{
		if (y >= HEIGHT)
			return Video.SUB_BG + (y - HEIGHT) * WIDTH * 2;

		return VRAM + y * WIDTH * 2;
	}

	public static void fill(int x, int y, int width, int height, int color)
	{
		Video.fillStacked(x, y, width, height, color);
	}

	public static void fillRGB(int dest, int stride, int width, int height, int color)
	{
		for (int y = 0; y < height; y++)
		{
			Video.armFillMem32(dest, color, width * 4);
			dest += stride * 4;
		}
	}

	public static void presentScaled(int[] pixels, int offset, int width, int height, boolean bgr, boolean stacked)
	{
		if (columns == null)
			columns = new int[WIDTH];

		if (sourceWidth != width)
		{
			for (int x = 0; x < WIDTH; x++)
				columns[x] = x * width / WIDTH;

			sourceWidth = width;
		}

		int map = MAGIC.addr(columns[0]);
		int rows = stacked ? CANVAS_HEIGHT : HEIGHT;
		int previous = -1, flags = bgr ? 1 : 0;
		for (int y = 0; y < rows; y++)
		{
			int row = offset + y * height / rows * width;
			int dest = rowAddress(y);

			// The lower display requires an opaque bit even if the hinge repeats a source row.
			if (y == HEIGHT)
				flags |= 0x10000;

			if (row == previous && y != HEIGHT)
				armCopyMem32(dest, dest - WIDTH * 2, WIDTH * 2);
			else
				convert(flags, map, MAGIC.addr(pixels[row]), dest);

			previous = row;
		}
	}

	// ARM9 reads one mapped scanline. r5 caches the previous pixel and r7 its RGB555 value.
	// The low flag swaps red and blue. Shifting the flags right produces the display's opacity bit.
	private static void convert(int flags, int map, int source, int dest)
	{
		MAGIC.inline32(0xE28DC008); //add r12,sp,#8
		MAGIC.inline32(0xE89C000F); //ldmia r12,{r0-r3}
		MAGIC.inline32(0xE92D01F0); //push {r4-r8}
		MAGIC.inline32(0xE3A04C01); //mov r4,#256
		MAGIC.inline32(0xE3A05000); //mov r5,#0
		MAGIC.inline32(0xE1A070A3); //mov r7,r3,lsr#1

		// next:
		MAGIC.inline32(0xE4926004); //ldr r6,[r2],#4
		MAGIC.inline32(0xE7916106); //ldr r6,[r1,r6,lsl#2]
		MAGIC.inline32(0xE1560005); //cmp r6,r5
		MAGIC.inline32(0x0A00000B); //beq store
		MAGIC.inline32(0xE1A05006); //mov r5,r6
		MAGIC.inline32(0xE1A07326); //mov r7,r6,lsr#6
		MAGIC.inline32(0xE2077E3E); //and r7,r7,#0x3e0
		MAGIC.inline32(0xE1A089A6); //mov r8,r6,lsr#19
		MAGIC.inline32(0xE208801F); //and r8,r8,#31
		MAGIC.inline32(0xE206C0F8); //and r12,r6,#0xf8
		MAGIC.inline32(0xE3130001); //tst r3,#1
		MAGIC.inline32(0x01877008); //orreq r7,r7,r8
		MAGIC.inline32(0x0187738C); //orreq r7,r7,r12,lsl#7
		MAGIC.inline32(0x11877508); //orrne r7,r7,r8,lsl#10
		MAGIC.inline32(0x118771AC); //orrne r7,r7,r12,lsr#3
		MAGIC.inline32(0xE18770A3); //orr r7,r7,r3,lsr#1

		// store:
		MAGIC.inline32(0xE0C070B2); //strh r7,[r0],#2
		MAGIC.inline32(0xE2544001); //subs r4,r4,#1
		MAGIC.inline32(0x1AFFFFEC); //bne next
		MAGIC.inline32(0xE8BD01F0); //pop {r4-r8}
	}

	public static void presentRGB(int source)
	{
		int dest = VRAM;
		for (int i = 0; i < WIDTH * HEIGHT; i++)
		{
			int color = MAGIC.rMem32(source);
			int rgb = (color >> 19 & 31) | (color >> 6 & 0x3E0) | (color << 7 & 0x7C00);
			MAGIC.wMem16(dest, (short) rgb);
			source += 4;
			dest += 2;
		}
	}
}

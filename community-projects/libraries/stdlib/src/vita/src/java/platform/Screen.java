package java.platform;

import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import vita.Input;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = true, RETAINS_FRAME = false;

	private static final int WIDTH = 960, HEIGHT = 544;
	private static final int USER_CDRAM_RW = 0x09408060, NEXT_FRAME = 1;
	// Round each scanout buffer up to the 256 KiB CDRAM allocation granularity.
	private static final int SIZE = (WIDTH * HEIGHT * 4 + 0x3FFFF) & ~0x3FFFF;
	private static final byte[] name = {(byte) 'J', (byte) 'a', (byte) 'x', (byte) 'o', (byte) 'n', (byte) 0};
	private static final int[] framebuffer = new int[6];
	private static final int[] columns = new int[WIDTH];
	private static int block, base, page, left, top, width, height, lastX, lastY;
	private static int sourceWidth, previousFirst, previousLast;
	private static BufferedImage previousImage;
	private static boolean opened, touching;

	@Link
	private static native int sceKernelAllocMemBlock(int name, int type, int size, int options);

	@Link
	private static native int sceKernelGetMemBlockBase(int block, int address);

	@Link
	private static native int sceKernelFreeMemBlock(int block);

	@Link
	private static native int sceDisplaySetFrameBuf(int buffer, int sync);

	@Link
	private static native int sceDisplayWaitVblankStart();

	@Link
	private static native int memset(int dest, int value, int size);

	public static void open(int canvasWidth, int canvasHeight)
	{
		if (opened || canvasWidth <= 0 || canvasHeight <= 0 || canvasWidth > 0x7FFFFFFF / WIDTH || canvasHeight > 0x7FFFFFFF / WIDTH)
			rte.DynamicRuntime.rtError();

		width = WIDTH;
		height = HEIGHT;

		if (canvasWidth * HEIGHT > canvasHeight * WIDTH)
			height = Math.max(1, canvasHeight * WIDTH / canvasWidth);
		else
			width = Math.max(1, canvasWidth * HEIGHT / canvasHeight);

		left = (WIDTH - width) / 2;
		top = (HEIGHT - height) / 2;

		block = sceKernelAllocMemBlock(MAGIC.addr(name[0]), USER_CDRAM_RW, SIZE * 2, 0);
		if (block < 0)
			rte.DynamicRuntime.rtError();

		if (sceKernelGetMemBlockBase(block, MAGIC.addr(framebuffer[1])) < 0)
		{
			sceKernelFreeMemBlock(block);
			rte.DynamicRuntime.rtError();
		}

		base = framebuffer[1];
		memset(base, 0, SIZE * 2);
		page = 0;

		// SceDisplayFrameBuf uses a pitch in pixels and format zero for A8B8G8R8.
		framebuffer[0] = 24;
		framebuffer[2] = WIDTH;
		framebuffer[3] = 0;
		framebuffer[4] = WIDTH;
		framebuffer[5] = HEIGHT;
		Input.sampleTouch(true);
		opened = true;
	}

	public static void close()
	{
		if (!opened)
			return;

		Input.sampleTouch(false);
		sceDisplaySetFrameBuf(0, NEXT_FRAME);
		sceDisplayWaitVblankStart();
		sceKernelFreeMemBlock(block);
		previousImage = null;
		sourceWidth = 0;
		touching = false;
		opened = false;
	}

	public static void run(Frame frame)
	{
		if (!opened)
		{
			// Match the native renderer's centered 4:3 viewport.
			width = HEIGHT * 4 / 3;
			height = HEIGHT;
			left = (WIDTH - width) / 2;
			top = 0;
			Input.sampleTouch(true);
		}

		int previous = 0;
		while (frame.isVisible())
		{
			if (opened)
				sceDisplayWaitVblankStart();

			int keys = Input.held();
			boolean focused = (keys & Input.INTERCEPTED) == 0;
			frame.dispatchFocus(focused);

			if (!focused)
				keys = 0;

			if ((keys & Input.SELECT) != 0)
				break;

			button(frame, previous, keys, Input.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Input.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, Input.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, Input.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Input.CROSS | Input.START, KeyEvent.VK_SPACE);
			button(frame, previous, keys, Input.CIRCLE, KeyEvent.VK_ESCAPE);
			previous = keys;

			pointer(frame, focused && Input.readTouch());

			if (frame.isVisible())
				frame.dispatchFrame();
		}

		if (!opened)
		{
			Input.sampleTouch(false);
			touching = false;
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

	private static void pointer(Frame frame, boolean pressed)
	{
		if (pressed)
		{
			int x = Input.touchX() - left;
			int y = Input.touchY() - top;

			if (!touching && (x < 0 || x >= width || y < 0 || y >= height))
				return;

			x = Math.max(0, Math.min(width - 1, x)) * frame.getWidth() / width;
			y = Math.max(0, Math.min(height - 1, y)) * frame.getHeight() / height;

			if (!touching)
				frame.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
			else if (x != lastX || y != lastY)
				frame.dispatchMouse(MouseEvent.MOUSE_DRAGGED, x, y, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK, x - lastX, y - lastY);

			lastX = x;
			lastY = y;
		}
		else if (touching)
			frame.dispatchMouse(MouseEvent.MOUSE_RELEASED, lastX, lastY, MouseEvent.BUTTON1, 0);

		touching = pressed;
	}

	// ARM stores the last argument at r9 + 8. The display expects opaque A8B8G8R8.
	private static void convert(int source, int map, int dest, int count, int rgb)
	{
		MAGIC.inline32(0xE92D0030); //push {r4,r5}
		MAGIC.inline32(0xE289C008); //add ip,r9,#8
		MAGIC.inline32(0xE89C001F); //ldmia ip,{r0-r4}
		MAGIC.inline32(0xE3500000); //cmp r0,#0
		MAGIC.inline32(0x0A000008); //beq bgr

		// rgb:
		MAGIC.inline32(0xE4935004); //ldr r5,[r3],#4
		MAGIC.inline32(0xE794C105); //ldr ip,[r4,r5,lsl#2]
		MAGIC.inline32(0xE6BFCF3C); //rev ip,ip
		MAGIC.inline32(0xE1A0C46C); //ror ip,ip,#8
		MAGIC.inline32(0xE38CC4FF); //orr ip,ip,#0xff000000
		MAGIC.inline32(0xE482C004); //str ip,[r2],#4
		MAGIC.inline32(0xE2511001); //subs r1,r1,#1
		MAGIC.inline32(0x1AFFFFF7); //bne rgb
		MAGIC.inline32(0xEA000005); //b done

		// bgr:
		MAGIC.inline32(0xE4935004); //ldr r5,[r3],#4
		MAGIC.inline32(0xE794C105); //ldr ip,[r4,r5,lsl#2]
		MAGIC.inline32(0xE38CC4FF); //orr ip,ip,#0xff000000
		MAGIC.inline32(0xE482C004); //str ip,[r2],#4
		MAGIC.inline32(0xE2511001); //subs r1,r1,#1
		MAGIC.inline32(0x1AFFFFF9); //bne bgr

		// done:
		MAGIC.inline32(0xE8BD0030); //pop {r4,r5}
	}

	public static void present(BufferedImage image)
	{
		if (opened)
			present(image, 0, image.getHeight());
	}

	static void present(BufferedImage image, int first, int last)
	{
		if (!opened)
			return;

		if (previousImage != image)
		{
			previousImage = image;
			first = 0;
			last = image.getHeight();
			previousFirst = first;
			previousLast = last;
		}

		// Each page also needs the changes submitted to the other page last frame.
		int start = Math.min(first, previousFirst), end = Math.max(last, previousLast);
		previousFirst = first;
		previousLast = last;

		if (start < end)
			draw(image, start, end);

		framebuffer[1] = base + page;
		if (sceDisplaySetFrameBuf(MAGIC.addr(framebuffer[0]), NEXT_FRAME) < 0)
			rte.DynamicRuntime.rtError();

		page = SIZE - page;
	}

	private static void draw(BufferedImage image, int first, int last)
	{
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset(), stride = image.getWidth(), rows = image.getHeight();
		int type = image.getType();
		int rgb = type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB ? 1 : 0;

		if (stride > 0x7FFFFFFF / width || rows > 0x7FFFFFFF / height)
			rte.DynamicRuntime.rtError();

		if (sourceWidth != stride)
		{
			for (int x = 0; x < width; x++)
				columns[x] = x * stride / width;

			sourceWidth = stride;
		}

		// Round both edges up to invert nearest-neighbor sampling.
		int start = first == 0 ? 0 : (first * height - 1) / rows + 1;
		int end = (last * height - 1) / rows + 1;
		int dest = base + page + ((top + start) * WIDTH + left) * 4;
		int map = MAGIC.addr(columns[0]);
		for (int y = start; y < end; y++)
		{
			int row = offset + y * rows / height * stride;
			convert(MAGIC.addr(pixels[row]), map, dest, width, rgb);
			dest += WIDTH * 4;
		}
	}
}

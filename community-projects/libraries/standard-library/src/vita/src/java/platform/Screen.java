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
public final class Screen
{
	private static final int WIDTH = 960, HEIGHT = 544;
	private static final int USER_CDRAM_RW = 0x09408060, NEXT_FRAME = 1;
	// Round each scanout buffer up to the 256 KiB CDRAM allocation granularity.
	private static final int SIZE = (WIDTH * HEIGHT * 4 + 0x3FFFF) & ~0x3FFFF;
	private static final byte[] name = {(byte) 'J', (byte) 'a', (byte) 'x', (byte) 'o', (byte) 'n', (byte) 0};
	private static final int[] framebuffer = new int[6];
	private static final int[] columns = new int[WIDTH];
	private static int block, base, page, left, top, width, height, lastX, lastY;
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
		touching = false;
		opened = false;
	}

	public static void run(Frame frame)
	{
		int previous = 0;
		while (frame.isVisible())
		{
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

	public static void present(BufferedImage image)
	{
		if (!opened)
			return;

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset(), stride = image.getWidth(), rows = image.getHeight();
		int type = image.getType();
		boolean rgb = type == BufferedImage.TYPE_INT_ARGB || type == BufferedImage.TYPE_INT_RGB;

		if (stride > 0x7FFFFFFF / width || rows > 0x7FFFFFFF / height)
			rte.DynamicRuntime.rtError();

		for (int x = 0; x < width; x++)
			columns[x] = x * stride / width;

		int dest = base + page + (top * WIDTH + left) * 4;
		for (int y = 0; y < height; y++)
		{
			int row = offset + y * rows / height * stride;
			for (int x = 0; x < width; x++)
			{
				int color = pixels[row + columns[x]];

				if (rgb)
					color = (color & 0xFF00) | (color & 255) << 16 | (color >> 16 & 255);

				MAGIC.wMem32(dest + x * 4, color | 0xFF000000);
			}

			dest += WIDTH * 4;
		}

		framebuffer[1] = base + page;
		if (sceDisplaySetFrameBuf(MAGIC.addr(framebuffer[0]), NEXT_FRAME) < 0)
			rte.DynamicRuntime.rtError();

		page = SIZE - page;
	}
}

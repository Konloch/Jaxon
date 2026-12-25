package java.platform;

import ctr.Input;
import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = true, RETAINS_FRAME = false;

	private static final int TOP = 0, BOTTOM = 1, LEFT = 0, RGBA8 = 0, VBLANK = 2;
	private static final int WIDTH = 320, HEIGHT = 240, TOP_WIDTH = 400;
	private static final int MARGIN = (TOP_WIDTH - WIDTH) / 2 * HEIGHT * 4;
	private static final int[] rows = new int[HEIGHT * 2];
	private static final int[] columns = new int[WIDTH];
	private static BufferedImage previousImage;
	private static int sourceWidth, sourceHeight, previousFirst, previousLast;
	private static int lastX, lastY, clear;
	private static boolean opened, touching;

	@Link
	private static native void gfxInit(int topFormat, int bottomFormat, boolean vram);

	@Link
	private static native void gfxExit();

	@Link
	private static native int gfxGetFramebuffer(int screen, int side, int width, int height);

	@Link
	private static native void gfxFlushBuffers();

	@Link
	private static native void gfxSwapBuffers();

	@Link
	private static native void gspWaitForEvent(int event, boolean next);

	@Link
	private static native int memset(int dest, int value, int bytes);

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		gfxInit(RGBA8, RGBA8, false);
		clear = 2;
		opened = true;
	}

	public static void close()
	{
		if (!opened)
			return;

		gfxExit();
		previousImage = null;
		touching = false;
		opened = false;
	}

	public static void run(Frame frame)
	{
		int previous = 0;
		while (frame.isVisible() && Input.aptMainLoop())
		{
			Input.hidScanInput();
			boolean focused = Input.aptIsActive();
			frame.dispatchFocus(focused);

			int keys = focused ? Input.hidKeysHeld() : 0;
			if ((keys & Input.START) != 0)
				break;

			button(frame, previous, keys, Input.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Input.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, Input.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, Input.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Input.A, KeyEvent.VK_SPACE);
			button(frame, previous, keys, Input.B, KeyEvent.VK_ESCAPE);
			previous = keys;

			pointer(frame, (keys & Input.TOUCH) != 0);
			if (frame.isVisible())
				frame.dispatchFrame();

			if (frame.isVisible())
				gspWaitForEvent(VBLANK, true);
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
			Input.readTouch();
			int x = Input.touchX() * frame.getWidth() / WIDTH;
			int y = (HEIGHT + Input.touchY()) * frame.getHeight() / (HEIGHT * 2);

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

	// ARM stores the last argument at r9 + 8. Both LCDs expect opaque R8G8B8A8.
	private static void convert(int source, int map, int dest, int count, int bgr)
	{
		MAGIC.inline32(0xE92D0030); //push {r4,r5}
		MAGIC.inline32(0xE289C008); //add ip,r9,#8
		MAGIC.inline32(0xE89C001F); //ldmia ip,{r0-r4}
		MAGIC.inline32(0xE3500000); //cmp r0,#0
		MAGIC.inline32(0x1A000007); //bne bgr

		// rgb:
		MAGIC.inline32(0xE4935004); //ldr r5,[r3],#4
		MAGIC.inline32(0xE794C105); //ldr ip,[r4,r5,lsl#2]
		MAGIC.inline32(0xE1A0C40C); //lsl ip,ip,#8
		MAGIC.inline32(0xE38CC0FF); //orr ip,ip,#255
		MAGIC.inline32(0xE482C004); //str ip,[r2],#4
		MAGIC.inline32(0xE2511001); //subs r1,r1,#1
		MAGIC.inline32(0x1AFFFFF8); //bne rgb
		MAGIC.inline32(0xEA000006); //b done

		// bgr:
		MAGIC.inline32(0xE4935004); //ldr r5,[r3],#4
		MAGIC.inline32(0xE794C105); //ldr ip,[r4,r5,lsl#2]
		MAGIC.inline32(0xE6BFCF3C); //rev ip,ip
		MAGIC.inline32(0xE38CC0FF); //orr ip,ip,#255
		MAGIC.inline32(0xE482C004); //str ip,[r2],#4
		MAGIC.inline32(0xE2511001); //subs r1,r1,#1
		MAGIC.inline32(0x1AFFFFF8); //bne bgr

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

		int width = image.getWidth(), height = image.getHeight();

		if (previousImage != image)
		{
			previousImage = image;
			first = 0;
			last = height;
			previousFirst = first;
			previousLast = last;
		}
		else if (first >= last)
			return;

		// The back buffers also need the changes made on the previous swap.
		int start = Math.min(first, previousFirst), end = Math.max(last, previousLast);
		previousFirst = first;
		previousLast = last;

		if (width > 0x7FFFFFFF / WIDTH || height > 0x7FFFFFFF / (HEIGHT * 2))
			rte.DynamicRuntime.rtError();

		if (sourceWidth != width || sourceHeight != height)
		{
			for (int x = 0; x < WIDTH; x++)
				columns[x] = x * width / WIDTH * 4;

			// Both LCDs are rotated. Each column starts at the bottom and runs upward.
			for (int y = 0; y < HEIGHT * 2; y++)
				rows[y] = (HEIGHT * 2 - 1 - y) * height / (HEIGHT * 2) * width;

			sourceWidth = width;
			sourceHeight = height;
		}

		// Round both edges up to invert nearest-neighbor sampling across the hinge.
		start = start == 0 ? 0 : (start * (HEIGHT * 2) - 1) / height + 1;
		end = (end * (HEIGHT * 2) - 1) / height + 1;
		int top = gfxGetFramebuffer(TOP, LEFT, 0, 0);
		int bottom = gfxGetFramebuffer(BOTTOM, LEFT, 0, 0);

		// Clear the side borders once for each of the two top buffers.
		if (clear > 0)
		{
			memset(top, 0, MARGIN);
			memset(top + MARGIN + WIDTH * HEIGHT * 4, 0, MARGIN);
			clear--;
		}

		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int source = MAGIC.addr(pixels[buffer.getOffset()]);
		int type = image.getType();
		int bgr = type == BufferedImage.TYPE_INT_ABGR || type == BufferedImage.TYPE_INT_BGR ? 1 : 0;

		draw(source, top + MARGIN, bgr, 0, start, end);
		draw(source, bottom, bgr, HEIGHT, start, end);
		gfxFlushBuffers();
		gfxSwapBuffers();
	}

	private static void draw(int source, int dest, int bgr, int firstRow, int start, int end)
	{
		start = Math.max(start, firstRow);
		end = Math.min(end, firstRow + HEIGHT);
		if (start >= end)
			return;

		int map = MAGIC.addr(rows[HEIGHT * 2 - end]);
		dest += (firstRow + HEIGHT - end) * 4;

		for (int x = 0; x < WIDTH; x++)
		{
			convert(source + columns[x], map, dest, end - start, bgr);
			dest += HEIGHT * 4;
		}
	}
}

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
public final class Screen
{
	private static final int TOP = 0, BOTTOM = 1, LEFT = 0, RGBA8 = 0, VBLANK = 2;
	private static final int WIDTH = 320, HEIGHT = 240, TOP_WIDTH = 400;
	private static final int MARGIN = (TOP_WIDTH - WIDTH) / 2 * HEIGHT * 4;
	private static final int[] rows = new int[HEIGHT];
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

	public static void present(BufferedImage image)
	{
		if (!opened)
			return;

		int top = gfxGetFramebuffer(TOP, LEFT, 0, 0);
		int bottom = gfxGetFramebuffer(BOTTOM, LEFT, 0, 0);

		// Clear the side borders once for each of the two top buffers.
		if (clear > 0)
		{
			memset(top, 0, MARGIN);
			memset(top + MARGIN + WIDTH * HEIGHT * 4, 0, MARGIN);
			clear--;
		}

		draw(image, top + MARGIN, 0);
		draw(image, bottom, HEIGHT);
		gfxFlushBuffers();
		gfxSwapBuffers();
	}

	private static void draw(BufferedImage image, int dest, int firstRow)
	{
		DataBufferInt buffer = image.getRaster().getDataBuffer();
		int[] pixels = buffer.getData();
		int offset = buffer.getOffset();
		int width = image.getWidth(), height = image.getHeight();
		int type = image.getType();
		boolean bgr = type == BufferedImage.TYPE_INT_ABGR || type == BufferedImage.TYPE_INT_BGR;

		// Both LCDs are rotated. Each column starts at the bottom and runs upward.
		for (int y = 0; y < HEIGHT; y++)
			rows[y] = offset + (firstRow + HEIGHT - 1 - y) * height / (HEIGHT * 2) * width;

		for (int x = 0; x < WIDTH; x++)
		{
			int column = x * width / WIDTH;
			for (int y = 0; y < HEIGHT; y++)
			{
				int color = pixels[rows[y] + column];

				if (bgr)
					color = (color & 0xFF00) | (color & 255) << 16 | (color >> 16 & 255);

				MAGIC.wMem32(dest, color << 8 | 255);
				dest += 4;
			}
		}
	}
}

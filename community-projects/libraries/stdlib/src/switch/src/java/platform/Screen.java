package java.platform;

import java.awt.Frame;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import nx.Input;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Screen
{
	static final boolean HAS_POINTER = true, RETAINS_FRAME = false;

	private static final int BGRA_8888 = 5;
	private static final long[] framebuffer = new long[10];
	private static final int[] stride = new int[1];
	private static int width, height, lastX, lastY;
	private static BufferedImage previousImage;
	private static long previousBuffer;
	private static int previousPitch;
	private static boolean opened, touching;

	@Link
	private static native long nwindowGetDefault();

	@Link
	private static native int framebufferCreate(long fb, long window, int width, int height, int format, int buffers);

	@Link
	private static native int framebufferMakeLinear(long fb);

	@Link
	private static native long framebufferBegin(long fb, long stride);

	@Link
	private static native void framebufferEnd(long fb);

	@Link
	private static native void framebufferClose(long fb);

	@Link
	private static native long memcpy(long dest, long source, long size);

	public static void open(int width, int height)
	{
		if (opened || width <= 0 || height <= 0)
			rte.DynamicRuntime.rtError();

		long fb = MAGIC.addr(framebuffer[0]);
		if (framebufferCreate(fb, nwindowGetDefault(), width, height, BGRA_8888, 2) != 0)
			rte.DynamicRuntime.rtError();

		if (framebufferMakeLinear(fb) != 0)
		{
			framebufferClose(fb);
			rte.DynamicRuntime.rtError();
		}

		Screen.width = width;
		Screen.height = height;
		opened = true;
		Input.init();
		Input.hidInitializeTouchScreen();
	}

	public static void close()
	{
		if (!opened)
			return;

		framebufferClose(MAGIC.addr(framebuffer[0]));
		previousImage = null;
		touching = false;
		opened = false;
	}

	public static void run(Frame frame)
	{
		if (!opened)
		{
			Input.init();
			Input.hidInitializeTouchScreen();
		}

		int previous = 0;
		while (frame.isVisible() && Input.appletMainLoop())
		{
			Input.update();
			if ((Input.pressed() & Input.PLUS) != 0)
				break;

			boolean focused = Input.appletGetFocusState() == 1;
			frame.dispatchFocus(focused);

			int keys = focused ? (int) Input.held() : 0;
			button(frame, previous, keys, Input.LEFT, KeyEvent.VK_LEFT);
			button(frame, previous, keys, Input.RIGHT, KeyEvent.VK_RIGHT);
			button(frame, previous, keys, Input.UP, KeyEvent.VK_UP);
			button(frame, previous, keys, Input.DOWN, KeyEvent.VK_DOWN);
			button(frame, previous, keys, Input.A, KeyEvent.VK_SPACE);
			button(frame, previous, keys, Input.B, KeyEvent.VK_ESCAPE);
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
			int x = Input.touchX() * frame.getWidth() / 1280;
			int y = Input.touchY() * frame.getHeight() / 720;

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
		if (opened)
			present(image, 0, image.getHeight());
	}

	static void present(BufferedImage image, int first, int last)
	{
		if (!opened)
			return;

		long fb = MAGIC.addr(framebuffer[0]);
		long dest = framebufferBegin(fb, MAGIC.addr(stride[0]));
		int pitch = stride[0];

		if (image.getType() == BufferedImage.TYPE_INT_ARGB && image.getWidth() == width && image.getHeight() == height)
		{
			// libnx keeps one linear shadow buffer across swaps.
			if (image != previousImage || dest != previousBuffer || pitch != previousPitch)
			{
				first = 0;
				last = height;
				previousImage = image;
				previousBuffer = dest;
				previousPitch = pitch;
			}

			if (first < last)
			{
				// Packed Java ARGB is BGRA in little-endian memory.
				DataBufferInt buffer = image.getRaster().getDataBuffer();
				int[] pixels = buffer.getData();
				long source = MAGIC.addr(pixels[buffer.getOffset() + first * width]);
				int bytes = width * 4;
				dest += first * (long) pitch;

				if (pitch == bytes)
					memcpy(dest, source, bytes * (long) (last - first));
				else
				{
					for (int row = first; row < last; row++)
					{
						memcpy(dest, source, bytes);
						dest += pitch;
						source += bytes;
					}
				}
			}
		}
		else
		{
			previousImage = null;

			for (int y = 0; y < height; y++)
			{
				int row = y * image.getHeight() / height;
				for (int x = 0; x < width; x++)
					MAGIC.wMem32(dest + x * 4, image.getRGB(x * image.getWidth() / width, row));

				dest += pitch;
			}
		}

		framebufferEnd(fb);
	}
}

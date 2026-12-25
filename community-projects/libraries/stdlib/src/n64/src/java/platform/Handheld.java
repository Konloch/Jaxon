package java.platform;

import n64.Input;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class Handheld
{
	static final int WIDTH = Screen.WIDTH, HEIGHT = Screen.HEIGHT;
	static final int LEFT = Input.LEFT, RIGHT = Input.RIGHT, ACTION = Input.A | Input.START, EXIT = 0;
	private static final int FMT_RGBA32 = 3;
	private static final int[] surface = new int[3];
	private static final int[] pixels = new int[WIDTH * HEIGHT];
	private static int dirty;

	@Link
	private static native void graphics_draw_box(int surface, int x, int y, int width, int height, int color);

	@Link
	private static native void wait_ms(int millis);

	static int readKeys()
	{
		Input.update();
		return Input.held();
	}

	static void fill(int x, int y, int width, int height, int color)
	{
		if (surface[2] == 0)
		{
			// libdragon surface_make_linear packs flags, width, height and stride as big-endian halfwords.
			surface[0] = FMT_RGBA32 << 16 | WIDTH;
			surface[1] = HEIGHT << 16 | WIDTH * 4;
			surface[2] = MAGIC.addr(pixels[0]);
		}

		graphics_draw_box(MAGIC.addr(surface[0]), x, y, width, height, color << 8 | 255);

		// One bit per eight scanlines. GameCanvas has already clipped the rectangle.
		int first = y >> 3, end = (y + height + 7) >> 3;
		dirty |= (1 << end) - (1 << first);
	}

	static void present()
	{
		if (dirty != 0)
		{
			Screen.present(surface[2], dirty);
			dirty = 0;
		}
		else
			wait_ms(16);
	}
}

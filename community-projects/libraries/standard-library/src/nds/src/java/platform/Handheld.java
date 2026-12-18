package java.platform;

import nds.Input;
import nds.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Handheld
{
	public static final int WIDTH = Video.WIDTH, HEIGHT = Video.HEIGHT, VRAM = Video.VRAM;
	public static final int CANVAS_HEIGHT = HEIGHT * 2;
	public static final int TOUCH = Input.TOUCH;
	public static final int LEFT = Input.LEFT, RIGHT = Input.RIGHT, ACTION = Input.A | Input.START;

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

	public static void fill(int x, int y, int width, int height, int color)
	{
		Video.fillStacked(x, y, width, height, color);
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

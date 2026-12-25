package app;

import ctr.Input;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	private static final int TOP = 0, BOTTOM = 1, LEFT = 0, RGBA8 = 0, VBLANK = 2;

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

	public static void main(String[] args)
	{
		gfxInit(RGBA8, RGBA8, false);

		int previous = -1;
		while (Input.aptMainLoop())
		{
			Input.hidScanInput();
			int keys = Input.aptIsActive() ? Input.hidKeysHeld() : 0;

			if ((keys & Input.START) != 0)
				break;

			int held = keys & Input.A;
			if (held != previous)
			{
				int color = held == 0 ? 0xFF0000FF : 0x00FF00FF;
				draw(TOP, 400, color);
				draw(BOTTOM, 320, color);
				gfxFlushBuffers();
				gfxSwapBuffers();
				previous = held;
			}

			gspWaitForEvent(VBLANK, true);
		}

		gfxExit();
	}

	private static void draw(int screen, int width, int color)
	{
		// The rotated display stores each column in 240 consecutive pixels.
		int address = gfxGetFramebuffer(screen, LEFT, 0, 0);
		int margin = (width - 320) / 2 * 240;
		for (int i = 0; i < width * 240; i++)
			MAGIC.wMem32(address + i * 4, i < margin || i >= margin + 320 * 240 ? 0 : color);
	}
}

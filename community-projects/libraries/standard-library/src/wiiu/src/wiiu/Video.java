package wiiu;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Video
{
	public static final int TV = 0, GAMEPAD = 1;
	private static final byte[] text = new byte[96];
	private static int tv, pad, tvSize, padSize, width, height, stride, work;

	@Link
	private static native void WHBProcInit();

	@Link("WHBProcIsRunning")
	public static native boolean running();

	@Link
	private static native void WHBProcShutdown();

	@Link
	private static native void OSScreenInit();

	@Link
	private static native int OSScreenGetBufferSizeEx(int screen);

	@Link
	private static native void OSScreenSetBufferEx(int screen, int address);

	@Link
	private static native void OSScreenEnableEx(int screen, boolean enable);

	@Link("OSScreenClearBufferEx")
	public static native void clear(int screen, int color);

	@Link
	private static native void OSScreenPutPixelEx(int screen, int x, int y, int color);

	@Link
	private static native void OSScreenPutFontEx(int screen, int column, int row, int message);

	@Link
	private static native void OSScreenFlipBuffersEx(int screen);

	@Link
	private static native void DCFlushRange(int address, int length);

	@Link
	private static native int memalign(int alignment, int size);

	@Link
	private static native void free(int address);

	public static void init()
	{
		WHBProcInit();
		OSScreenInit();
		tvSize = OSScreenGetBufferSizeEx(TV);
		padSize = OSScreenGetBufferSizeEx(GAMEPAD);
		tv = memalign(256, tvSize);
		pad = memalign(256, padSize);

		if (tv == 0 || pad == 0)
			rte.DynamicRuntime.rtError();

		OSScreenSetBufferEx(TV, tv);
		OSScreenSetBufferEx(GAMEPAD, pad);
		OSScreenEnableEx(TV, true);
		OSScreenEnableEx(GAMEPAD, true);

		// Each allocation holds two RGBX8 frames. SD rows are padded to 64 pixels.
		if (tvSize == 1280 * 720 * 8)
		{
			width = 1280;
			height = 720;
		}
		else if (tvSize == 1920 * 1080 * 8)
		{
			width = 1920;
			height = 1080;
		}
		else if (tvSize == 896 * 480 * 8)
		{
			width = 854;
			height = 480;
		}
		else
			rte.DynamicRuntime.rtError();

		stride = tvSize / (height * 2);

		// Ask OSScreen which half is writable, including after an application restart.
		MAGIC.wMem32(tv, 0);
		OSScreenPutPixelEx(TV, 0, 0, 0xFFFFFFFF);
		work = MAGIC.rMem32(tv) == 0 ? tv + tvSize / 2 : tv;
	}

	public static int getWidth()
	{
		return width;
	}

	public static int getHeight()
	{
		return height;
	}

	public static int getStride()
	{
		return stride;
	}

	public static int getBuffer()
	{
		return work;
	}

	public static void print(int screen, int x, int y, String message)
	{
		int count = Math.min(message.length(), text.length - 1);
		for (int i = 0; i < count; i++)
			text[i] = (byte) message.charAt(i);

		text[count] = 0;
		OSScreenPutFontEx(screen, x, y, MAGIC.addr(text[0]));
	}

	public static void flip(int screen)
	{
		if (screen == TV)
			DCFlushRange(work, tvSize / 2);
		else
			DCFlushRange(pad, padSize);

		OSScreenFlipBuffersEx(screen);

		if (screen == TV)
			work = work == tv ? tv + tvSize / 2 : tv;
	}

	public static void close()
	{
		OSScreenEnableEx(TV, false);
		OSScreenEnableEx(GAMEPAD, false);
		free(tv);
		free(pad);
		WHBProcShutdown();
	}
}

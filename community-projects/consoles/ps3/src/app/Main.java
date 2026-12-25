package app;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class Main
{
	private static final int SELECT = 0x10000, CROSS = 0x40;

	// Five rows of five pixels per letter in "HELLO WORLD".
	private static final int[] message = {
			0x118FE31, 0x1F87A1F, 0x108421F, 0x108421F, 0xE8C62E, 0,
			0x118D6AA, 0xE8C62E, 0x1E8FA51, 0x108421F, 0x1E8C63E
	};

	@Link
	private static native int ioPadInit(int ports);

	@Link
	private static native int ioPadGetData(int port, int data);

	@Link
	private static native void ps3Present(int pixels, int width, int height, int bgr);

	public static void main(String[] args)
	{
		int[] normal = draw(0xFFFFFFFF);
		int[] pressed = draw(0xFF58BFFF);
		int[] data = new int[33];

		if (ioPadInit(1) != 0)
			return;

		// The pad keeps its previous button state when the packet length is zero.
		int buttons = 0;
		while (true)
		{
			if (ioPadGetData(0, MAGIC.addr(data[0])) != 0)
				buttons = 0;
			else if (data[0] != 0)
				buttons = data[2];

			if ((buttons & SELECT) != 0)
				return;

			int[] pixels = (buttons & CROSS) != 0 ? pressed : normal;
			ps3Present(MAGIC.addr(pixels[0]), 320, 180, 0);
		}
	}

	private static int[] draw(int color)
	{
		int[] pixels = new int[320 * 180];
		for (int i = 0; i < pixels.length; i++)
			pixels[i] = 0xFF0D1A30;

		for (int i = 0; i < message.length; i++)
			for (int y = 0; y < 20; y++)
				for (int x = 0; x < 20; x++)
					if ((message[i] & (0x1000000 >> (y / 4 * 5 + x / 4))) != 0)
						pixels[(80 + y) * 320 + 30 + i * 24 + x] = color;

		return pixels;
	}
}

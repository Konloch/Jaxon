package app;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class Main
{
	private static final int BACK = 0x20, A = 0x1000;

	// Five rows of five pixels per letter in "HELLO WORLD".
	private static final int[] message = {
			0x118FE31, 0x1F87A1F, 0x108421F, 0x108421F, 0xE8C62E, 0,
			0x118D6AA, 0xE8C62E, 0x1E8FA51, 0x108421F, 0x1E8C63E
	};

	@Link
	private static native int XamInputGetState(int user, int flags, int state);

	@Link
	private static native void xboxPresent(int pixels, int width, int height, int bgr);

	public static void main(String[] args)
	{
		int[] normal = draw(0xFFFFFFFF);
		int[] pressed = draw(0xFF81D644);
		int[] state = new int[4];

		while (true)
		{
			// INPUT_STATE starts with the packet number followed by the 16-bit button mask.
			int buttons = XamInputGetState(0, 0, MAGIC.addr(state[0])) == 0 ? state[1] >>> 16 : 0;

			if ((buttons & BACK) != 0)
				return;

			int[] pixels = (buttons & A) != 0 ? pressed : normal;
			xboxPresent(MAGIC.addr(pixels[0]), 320, 240, 0);
		}
	}

	private static int[] draw(int color)
	{
		int[] pixels = new int[320 * 240];
		for (int i = 0; i < pixels.length; i++)
			pixels[i] = 0xFF101510;

		for (int i = 0; i < message.length; i++)
			for (int y = 0; y < 20; y++)
				for (int x = 0; x < 20; x++)
					if ((message[i] & (0x1000000 >> (y / 4 * 5 + x / 4))) != 0)
						pixels[(110 + y) * 320 + 30 + i * 24 + x] = color;

		return pixels;
	}
}

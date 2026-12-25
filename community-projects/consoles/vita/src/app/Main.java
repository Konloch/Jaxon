package app;

import vita.Input;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	private static final int WIDTH = 960, HEIGHT = 544, NEXT_FRAME = 1, USER_CDRAM_RW = 0x09408060;
	private static final int SIZE = (WIDTH * HEIGHT * 4 + 0x3FFFF) & ~0x3FFFF;
	private static final byte[] name = {(byte) 'H', (byte) 'e', (byte) 'l', (byte) 'l', (byte) 'o', (byte) 0};

	// Five rows of five pixels per letter in "HELLO FROM JAXON".
	private static final int[] message = {
			0x118FE31, 0x1F87A1F, 0x108421F, 0x108421F, 0xE8C62E, 0, 0x1F87A10, 0x1E8FA51,
			0xE8C62E, 0x11DD631, 0, 0x1F10A4C, 0xE8FE31, 0x1151151, 0xE8C62E, 0x11CD671
	};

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

	public static void main(String[] args)
	{
		// SceDisplayFrameBuf with a pitch of 960 pixels and A8B8G8R8 color.
		int[] display = {24, 0, WIDTH, 0, WIDTH, HEIGHT};
		int block = sceKernelAllocMemBlock(MAGIC.addr(name[0]), USER_CDRAM_RW, SIZE * 2, 0);

		if (block < 0)
			return;

		if (sceKernelGetMemBlockBase(block, MAGIC.addr(display[1])) < 0)
		{
			sceKernelFreeMemBlock(block);
			return;
		}

		int base = display[1];
		draw(base, 0xFFFFFFFF);
		draw(base + SIZE, 0xFFA0E542);

		int previous = -1;
		while (true)
		{
			int keys = Input.held();
			if ((keys & Input.INTERCEPTED) != 0)
				keys = 0;

			if ((keys & Input.SELECT) != 0)
				break;

			int held = keys & (Input.CROSS | Input.START);
			if (held != previous)
			{
				display[1] = held == 0 ? base : base + SIZE;
				if (sceDisplaySetFrameBuf(MAGIC.addr(display[0]), NEXT_FRAME) < 0)
					break;

				previous = held;
			}

			sceDisplayWaitVblankStart();
		}

		sceDisplaySetFrameBuf(0, NEXT_FRAME);
		sceDisplayWaitVblankStart();
		sceKernelFreeMemBlock(block);
	}

	private static void draw(int frame, int color)
	{
		for (int i = 0; i < WIDTH * HEIGHT; i++)
			MAGIC.wMem32(frame + i * 4, 0xFF301A0D);

		for (int i = 0; i < message.length; i++)
			for (int y = 0; y < 40; y++)
				for (int x = 0; x < 40; x++)
					if ((message[i] & (0x1000000 >> (y / 8 * 5 + x / 8))) != 0)
						MAGIC.wMem32(frame + ((252 + y) * WIDTH + 100 + i * 48 + x) * 4, color);
	}
}

package ps1;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Video
{
	public static final int WIDTH = 320, HEIGHT = 240;
	private static final int NTSC = 0;
	private static final int[] display = new int[5];
	private static final int[] pixels = new int[WIDTH * HEIGHT / 2];

	@Link
	private static native void ResetGraph(int mode);

	@Link
	private static native void SetVideoMode(int mode);

	@Link
	private static native void SetDispMask(int mask);

	@Link
	private static native void PutDispEnv(int address);

	@Link
	private static native int LoadImage(int rect, int data);

	@Link
	private static native int DrawSync(int mode);

	@Link
	public static native int VSync(int mode);

	public static void init()
	{
		ResetGraph(0);
		SetVideoMode(NTSC);
		SetDispMask(0);

		// DISPENV starts with a RECT of four halfwords. Use the default NTSC display range.
		display[0] = 0;
		display[1] = WIDTH | HEIGHT << 16;
	}

	public static int buffer()
	{
		return MAGIC.addr(pixels[0]);
	}

	// R3000: eight aligned words per block and an exact tail on each row.
	// Jaxon puts the last argument at fp + 8. Only caller-saved registers are used.
	public static void fillWords(int dest, int strideBytes, int widthWords, int height, int pair)
	{
		MAGIC.inline32(0x8FC80018); //lw t0,24(fp)
		MAGIC.inline32(0x8FC90014); //lw t1,20(fp)
		MAGIC.inline32(0x8FCA0010); //lw t2,16(fp)
		MAGIC.inline32(0x8FCB000C); //lw t3,12(fp)
		MAGIC.inline32(0x8FCC0008); //lw t4,8(fp)
		MAGIC.inline32(0x1940001B); //blez t2,done
		MAGIC.inline32(0x000A5080); //sll t2,t2,2
		MAGIC.inline32(0x19600019); //blez t3,done
		MAGIC.inline32(0x00000000); //nop

		// row:
		MAGIC.inline32(0x01006821); //addu t5,t0,zero
		MAGIC.inline32(0x010A7021); //addu t6,t0,t2
		MAGIC.inline32(0x254FFFE1); //addiu t7,t2,-31
		MAGIC.inline32(0x19E0000C); //blez t7,tail
		MAGIC.inline32(0x01094021); //addu t0,t0,t1

		// block:
		MAGIC.inline32(0xADAC0000); //sw t4,0(t5)
		MAGIC.inline32(0xADAC0004); //sw t4,4(t5)
		MAGIC.inline32(0xADAC0008); //sw t4,8(t5)
		MAGIC.inline32(0xADAC000C); //sw t4,12(t5)
		MAGIC.inline32(0xADAC0010); //sw t4,16(t5)
		MAGIC.inline32(0xADAC0014); //sw t4,20(t5)
		MAGIC.inline32(0xADAC0018); //sw t4,24(t5)
		MAGIC.inline32(0xADAC001C); //sw t4,28(t5)
		MAGIC.inline32(0x25EFFFE0); //addiu t7,t7,-32
		MAGIC.inline32(0x1DE0FFF6); //bgtz t7,block
		MAGIC.inline32(0x25AD0020); //addiu t5,t5,32

		// tail:
		MAGIC.inline32(0x11AE0005); //beq t5,t6,next
		MAGIC.inline32(0x256BFFFF); //addiu t3,t3,-1

		// word:
		MAGIC.inline32(0xADAC0000); //sw t4,0(t5)
		MAGIC.inline32(0x25AD0004); //addiu t5,t5,4
		MAGIC.inline32(0x15AEFFFD); //bne t5,t6,word
		MAGIC.inline32(0x00000000); //nop

		// next:
		MAGIC.inline32(0x1D60FFE9); //bgtz t3,row
		MAGIC.inline32(0x00000000); //nop

		// done:
		MAGIC.inline32(0x00000000); //nop
	}

	public static void swap()
	{
		// Alternate the two VRAM pages while reusing one CPU-side DMA buffer.
		int address = MAGIC.addr(display[0]);
		LoadImage(address, buffer());
		DrawSync(0);
		VSync(0);
		PutDispEnv(address);
		SetDispMask(1);
		display[0] ^= HEIGHT << 16;
	}

	public static void close()
	{
		SetDispMask(0);
	}
}

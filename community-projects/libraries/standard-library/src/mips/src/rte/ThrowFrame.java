package rte;

/**
 * @author Konloch
 * @date 12/19/2026
 */
class ThrowFrame
{
	@CompileTime
	private static final boolean N64 = MAGIC.getPlatform().equals("n64");
	@CompileTime
	private static final boolean PS2 = MAGIC.getPlatform().equals("ps2");

	@SJC.NoInline
	static void unwind(int frame, Throwable exception)
	{
		MAGIC.wMem32(frame + 24, (int) MAGIC.cast2Ref(exception));

		// The first argument follows the saved frame, return address and exception slot.
		if (PS2)
			MAGIC.inline32(0x8FC80020); //lw t0,32(fp)
		else if (N64)
			MAGIC.inline32(0x8FC80010); //lw t0,16(fp)
		else
			MAGIC.inline32(0x8FC8000C); //lw t0,12(fp)

		MAGIC.inline32(0x00000000); //nop
		MAGIC.inline32(0x8D090004); //lw t1,4(t0)
		MAGIC.inline32(0x8D100008); //lw s0,8(t0)
		MAGIC.inline32(0x8D11000C); //lw s1,12(t0)
		MAGIC.inline32(0x8D1E0010); //lw fp,16(t0)
		MAGIC.inline32(0x8D1D0014); //lw sp,20(t0)
		MAGIC.inline32(0x01200008); //jr t1
		MAGIC.inline32(0x00000000); //nop
	}
}

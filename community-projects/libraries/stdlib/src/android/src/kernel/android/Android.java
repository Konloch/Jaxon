package kernel.android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Android
{
	private static final int FINISH = 5;

	@NoInline
	public static long state()
	{
		long result = 0;

		MAGIC.inline32(0x914006A9); //add x9,x21,#4096
		MAGIC.inline32(0xF81F83A9); //stur x9,[x29,#-8]

		return result;
	}

	@NoInline
	public static long slot(int index)
	{
		long result = 0;

		MAGIC.inline32(0xF9400BA9); //ldr x9,[x29,#16]
		MAGIC.inline32(0xF8697AA9); //ldr x9,[x21,x9,lsl #3]
		MAGIC.inline32(0xF81F83A9); //stur x9,[x29,#-8]

		return result;
	}

	@NoInline
	public static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0xF9403BB0); //function address in x16
		MAGIC.inline32(0xF94033A0, 0xF9402BA1, 0xF94023A2); //a, b, c
		MAGIC.inline32(0xF9401BA3, 0xF94013A4, 0xF9400BA5); //d, e, f
		MAGIC.inline32(0xD63F0200); //blr x16
		MAGIC.inline32(0xF81F83A0); //stur x0,[x29,#-8]

		return result;
	}

	@NoInline
	public static float coordinate(long address, long event, int pointer)
	{
		long bits = 0;

		MAGIC.inline32(0xF9401BB0, 0xF94013A0, 0xF9400BA1); //address, event, pointer
		MAGIC.inline32(0xD63F0200, 0x1E260009); //blr x16; fmov w9,s0
		MAGIC.inline32(0xF81F83A9); //stur x9,[x29,#-8]

		return Float.intBitsToFloat((int) bits);
	}

	@NoInline
	public static void lock()
	{
		MAGIC.inline32(0x914006A9, 0x9100A129); //state + 40
		MAGIC.inline32(0x885FFD2A, 0x35FFFFEA); //ldaxr w10,[x9]; cbnz w10,retry
		MAGIC.inline32(0x5280002A, 0x880B7D2A); //mov w10,#1; stxr w11,w10,[x9]
		MAGIC.inline32(0x35FFFF8B); //cbnz w11,retry
	}

	@NoInline
	public static void unlock()
	{
		MAGIC.inline32(0x914006A9, 0x9100A129); //state + 40
		MAGIC.inline32(0x889FFD3F); //stlr wzr,[x9]
	}

	public static void finish()
	{
		lock();

		try
		{
			long state = state();
			if (MAGIC.rMem64(state + 32) == 0)
				call(slot(FINISH), MAGIC.rMem64(state), 0, 0, 0, 0, 0);
		}
		finally
		{
			unlock();
		}
	}
}

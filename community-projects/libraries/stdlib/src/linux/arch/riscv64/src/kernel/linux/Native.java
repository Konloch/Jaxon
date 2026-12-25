package kernel.linux;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class Native
{
	static long callback()
	{
		long method = MAGIC.rMem64(MAGIC.cast2Ref(MAGIC.clssDesc("Native")) + MAGIC.mthdOff("Native", "dispatch"));
		return method + MAGIC.getCodeOff();
	}

	@NativeCallback
	private static long dispatch(long a, long b, long c, long d)
	{
		return NativeCallback.dispatch(a, b, c, d);
	}

	static long slot(int index)
	{
		//Static Linux executables have no dynamic loader slots.
		return 0;
	}

	@NoInline
	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0x07043283); //function address in t0
		MAGIC.inline32(0x06043503, 0x05043583, 0x04043603); //a, b, c
		MAGIC.inline32(0x03043683, 0x02043703, 0x01043783); //d, e, f
		MAGIC.inline32(0x000280E7); //jalr t0
		MAGIC.inline32(0xFEA43C23); //sd a0,-8(s0)

		return result;
	}
}

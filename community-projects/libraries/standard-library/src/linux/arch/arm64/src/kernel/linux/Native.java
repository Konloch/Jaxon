package kernel.linux;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class Native
{
	static long callback()
	{
		return rte.ArmCallback.address();
	}

	static long slot(int index)
	{
		return MAGIC.rMem64(MAGIC.imageBase - index * 8L);
	}

	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0xF9403BB0); //function address in x16
		MAGIC.inline32(0xF94033A0, 0xF9402BA1, 0xF94023A2); //a, b, c
		MAGIC.inline32(0xF9401BA3, 0xF94013A4, 0xF9400BA5); //d, e, f
		MAGIC.inline32(0xD63F0200); //blr x16
		MAGIC.inline32(0xF81F83A0); //stur x0,[x29,#-8]

		return result;
	}
}

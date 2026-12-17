package kernel.linux;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class Native
{
	static long callback()
	{
		return rte.X86Callback.cdecl();
	}

	static long slot(int index)
	{
		return (long) MAGIC.rMem32(MAGIC.imageBase - index * 4) & 0xFFFFFFFFL;
	}

	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		int result = 0;

		//Save esp in a callee-saved register and align the stack for six cdecl arguments.
		MAGIC.inline(0x53, 0x89, 0xE3);
		MAGIC.inline(0x83, 0xE4, 0xF0, 0x83, 0xEC, 0x08);

		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, f);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, e);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, d);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, c);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, b);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, a);
		MAGIC.inline(0xFF, 0x55); MAGIC.inlineOffset(1, address);

		MAGIC.inline(0x89, 0xDC, 0x5B);
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, result);

		return (long) result & 0xFFFFFFFFL;
	}
}

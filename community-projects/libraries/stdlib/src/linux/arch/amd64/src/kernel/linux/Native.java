package kernel.linux;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class Native
{
	static long callback()
	{
		return rte.X86Callback.systemV();
	}

	static long slot(int index)
	{
		return MAGIC.rMem64(MAGIC.imageBase - index * 8L);
	}

	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		//Preserve SJC's class and instance registers, then align the native stack.
		MAGIC.inline(0x57, 0x56, 0x41, 0x54, 0x49, 0x89, 0xE4);
		MAGIC.inline(0x48, 0x83, 0xE4, 0xF0);

		MAGIC.inline(0x4C, 0x8B, 0x5D); MAGIC.inlineOffset(1, address);
		MAGIC.inline(0x48, 0x8B, 0x7D); MAGIC.inlineOffset(1, a);
		MAGIC.inline(0x48, 0x8B, 0x75); MAGIC.inlineOffset(1, b);
		MAGIC.inline(0x48, 0x8B, 0x55); MAGIC.inlineOffset(1, c);
		MAGIC.inline(0x48, 0x8B, 0x4D); MAGIC.inlineOffset(1, d);
		MAGIC.inline(0x4C, 0x8B, 0x45); MAGIC.inlineOffset(1, e);
		MAGIC.inline(0x4C, 0x8B, 0x4D); MAGIC.inlineOffset(1, f);

		MAGIC.inline(0x31, 0xC0, 0x41, 0xFF, 0xD3); //no vector arguments

		MAGIC.inline(0x4C, 0x89, 0xE4, 0x41, 0x5C, 0x5E, 0x5F);
		MAGIC.inline(0x48, 0x89, 0x45); MAGIC.inlineOffset(1, result);

		return result;
	}
}

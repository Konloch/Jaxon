package kernel.macos;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Native
{
	static final String ARCH = "amd64";

	//Intel Mach-O entry stores argc and argv before the bound libSystem function pointers.
	static long slot(int index)
	{
		return MAGIC.rMem64(0x100004000L + (long) index * 8);
	}

	static long call(long function, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		//Preserve SJC's class and instance registers, then align the native stack.
		MAGIC.inline(0x57, 0x56, 0x41, 0x54, 0x49, 0x89, 0xE4);
		MAGIC.inline(0x48, 0x83, 0xE4, 0xF0);

		MAGIC.inline(0x4C, 0x8B, 0x5D); MAGIC.inlineOffset(1, function);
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

	static void unwind(long frame, Throwable exception)
	{
		MAGIC.wMem64(frame + 48, MAGIC.cast2Ref(exception));

		MAGIC.inline(0x48, 0x8B, 0x45); MAGIC.inlineOffset(1, frame);
		MAGIC.inline(0x48, 0x8B, 0x78, 0x10); //restore rdi
		MAGIC.inline(0x48, 0x8B, 0x70, 0x18); //restore rsi
		MAGIC.inline(0x48, 0x8B, 0x68, 0x20); //restore rbp
		MAGIC.inline(0x48, 0x8B, 0x60, 0x28); //restore rsp

		MAGIC.inline(0xFF, 0x60, 0x08);       //jump to handler
	}

}

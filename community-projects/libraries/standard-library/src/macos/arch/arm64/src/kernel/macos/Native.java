package kernel.macos;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Native
{
	static final String ARCH = "arm64";

	static long slot(int index)
	{
		long result = 0;

		MAGIC.inline32(0xF9400BA9); //ldr x9,[x29,#16]
		MAGIC.inline32(0xF8697AA9); //ldr x9,[x21,x9,lsl #3]
		MAGIC.inline32(0xF81F83A9); //stur x9,[x29,#-8]

		return result;
	}

	static long call(long function, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0xF9403BB0); //ldr x16,[x29,#112]
		MAGIC.inline32(0xF94033A0, 0xF9402BA1, 0xF94023A2); //a, b, c
		MAGIC.inline32(0xF9401BA3, 0xF94013A4, 0xF9400BA5); //d, e, f

		//Darwin variadic calls with two fixed arguments also need c through f on the stack.
		MAGIC.inline32(0xA9BE0FE2, 0xA90117E4); //stp x2,x3,[sp,#-32]!; stp x4,x5,[sp,#16]

		MAGIC.inline32(0xD63F0200, 0x910083FF); //blr x16; add sp,sp,#32
		MAGIC.inline32(0xF81F83A0); //stur x0,[x29,#-8]

		return result;
	}

	static void unwind(long frame, Throwable exception)
	{
		MAGIC.inline32(0xF94013A9, 0xF9400BAA); //frame, exception
		MAGIC.inline32(0xF900192A, 0xF940052B); //store exception, load handler

		MAGIC.inline32(0xA9415133, 0xA942293D); //restore class, instance, frame and stack
		MAGIC.inline32(0x9100015F, 0xD61F0160); //mov sp,x10; br x11
	}
}

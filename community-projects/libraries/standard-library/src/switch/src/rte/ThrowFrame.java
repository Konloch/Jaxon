package rte;

/**
 * @author Konloch
 * @date 12/19/2026
 */
class ThrowFrame
{
	@SJC.NoInline
	static void unwind(long frame, Throwable exception)
	{
		MAGIC.inline32(0xF94013A9, 0xF9400BAA); //frame, exception
		MAGIC.inline32(0xF900192A, 0xF940052B); //store exception, load handler

		MAGIC.inline32(0xA9415133, 0xA942293D); //restore class, instance, frame and stack
		MAGIC.inline32(0x9100015F, 0xD61F0160); //mov sp,x10; br x11
	}
}

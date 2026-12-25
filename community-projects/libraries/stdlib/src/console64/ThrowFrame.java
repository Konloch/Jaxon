package rte;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class ThrowFrame
{
	@NoInline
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

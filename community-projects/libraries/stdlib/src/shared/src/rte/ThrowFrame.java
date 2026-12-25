package rte;

/**
 * @author Konloch
 * @since 12/8/2026
 */
class ThrowFrame
{
	static void unwind(int frame, Throwable exception)
	{
		MAGIC.wMem32(frame + 24, (int) MAGIC.cast2Ref(exception));

		MAGIC.inline(0x8B, 0x45);
		MAGIC.inlineOffset(1, frame);                   // mov eax,[ebp+frame]
		MAGIC.inline(0x8B, 0x78, 0x08, 0x8B, 0x70, 0x0C); // restore edi, esi
		MAGIC.inline(0x8B, 0x68, 0x10, 0x8B, 0x60, 0x14); // restore ebp, esp
		MAGIC.inline(0xFF, 0x60, 0x04);                 // jump to handler
	}
}

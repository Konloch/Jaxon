package rte;

/**
 * @author Konloch
 * @date 12/19/2026
 */
class ThrowFrame
{
	static void unwind(int frame, Throwable exception)
	{
		MAGIC.wMem32(frame + 24, (int) MAGIC.cast2Ref(exception));

		MAGIC.inline32(0x819D0004); //lwz r12,4(r29)
		MAGIC.inline32(0x818C0004); //lwz r12,4(r12)
		MAGIC.inline32(0x800C0004); //lwz r0,4(r12)
		MAGIC.inline32(0x7C0903A6); //mtctr r0
		MAGIC.inline32(0x83CC0008); //lwz r30,8(r12)
		MAGIC.inline32(0x83EC000C); //lwz r31,12(r12)
		MAGIC.inline32(0x83AC0010); //lwz r29,16(r12)
		MAGIC.inline32(0x838C0014); //lwz r28,20(r12)
		MAGIC.inline32(0x803D000C); //lwz r1,12(r29)
		MAGIC.inline32(0x4E800420); //bctr
	}
}

package rte;

/**
 * @author Konloch
 * @date 12/19/2026
 */
class ThrowFrame
{
	@SJC.NoInline
	static void unwind(int frame, Throwable exception)
	{
		MAGIC.inline32(0xE599000C, 0xE5991008); //frame, exception
		MAGIC.inline32(0xE5801018); //store exception

		MAGIC.inline32(0xE590A008, 0xE590B00C); //restore class and instance
		MAGIC.inline32(0xE5909010, 0xE590D014); //restore frame and stack
		MAGIC.inline32(0xE590F004); //jump to handler
	}
}

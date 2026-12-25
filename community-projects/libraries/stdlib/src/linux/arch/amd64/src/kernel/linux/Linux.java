package kernel.linux;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class Linux
{
	private static final int CLOSE = 3, EINTR = -4;

	public static long stack()
	{
		return MAGIC.rMem64(MAGIC.imageBase - 8);
	}

	public static long syscall(int number, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		//Preserve SJC's class and instance registers across the Linux syscall.
		MAGIC.inline(0x57, 0x56);
		MAGIC.inline(0x8B, 0x45); MAGIC.inlineOffset(1, number);
		MAGIC.inline(0x48, 0x8B, 0x7D); MAGIC.inlineOffset(1, a); //rdi
		MAGIC.inline(0x48, 0x8B, 0x75); MAGIC.inlineOffset(1, b); //rsi
		MAGIC.inline(0x48, 0x8B, 0x55); MAGIC.inlineOffset(1, c); //rdx
		MAGIC.inline(0x4C, 0x8B, 0x55); MAGIC.inlineOffset(1, d); //r10
		MAGIC.inline(0x4C, 0x8B, 0x45); MAGIC.inlineOffset(1, e); //r8
		MAGIC.inline(0x4C, 0x8B, 0x4D); MAGIC.inlineOffset(1, f); //r9
		MAGIC.inline(0x0F, 0x05);
		MAGIC.inline(0x5E, 0x5F);
		MAGIC.inline(0x48, 0x89, 0x45); MAGIC.inlineOffset(1, result);

		return result;
	}

	public static long call(int number, long a, long b, long c)
	{
		long result;
		do
		{
			result = syscall(number, a, b, c, 0, 0, 0);
		} while (result == EINTR && number != CLOSE);

		return result;
	}
}

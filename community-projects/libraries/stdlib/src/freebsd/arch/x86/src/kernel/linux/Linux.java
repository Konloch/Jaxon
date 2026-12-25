package kernel.linux;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class Linux
{
	public static final String ARCH = "x86";
	private static final int CLOSE = 6, EINTR = -4, LSEEK = 478;

	public static long stack()
	{
		return (long) MAGIC.rMem32(MAGIC.imageBase - 4) & 0xFFFFFFFFL;
	}

	public static long argument(int index)
	{
		return (long) MAGIC.rMem32((int) stack() + index * 4) & 0xFFFFFFFFL;
	}

	public static byte readByte(long address)
	{
		return MAGIC.rMem8((int) address);
	}

	public static long seek(int handle, long offset, int origin)
	{
		long result;
		do
		{
			result = syscall(LSEEK, handle, (int) offset, offset >>> 32, origin, 0, 0);
		} while (result == EINTR);

		return result;
	}

	public static long syscall(int number, long a, long b, long c, long d, long e, long f)
	{
		int low = 0, high = 0;

		//FreeBSD i386 takes stack arguments after a return address. mmap uses a 64-bit offset.
		MAGIC.inline(0x6A, 0x00);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, f);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, e);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, d);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, c);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, b);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, a);
		MAGIC.inline(0x50);
		MAGIC.inline(0x8B, 0x45); MAGIC.inlineOffset(1, number);
		MAGIC.inline(0xCD, 0x80);
		MAGIC.inline(0x73, 0x03, 0xF7, 0xD8, 0x99); //Return -errno in edx:eax on carry.
		MAGIC.inline(0x83, 0xC4, 0x20);
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, low);
		MAGIC.inline(0x89, 0x55); MAGIC.inlineOffset(1, high);

		if (number == LSEEK)
			return (long) high << 32 | ((long) low & 0xFFFFFFFFL);

		return low;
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

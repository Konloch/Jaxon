package kernel.linux;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Linux
{
	private static final int CLOSE = 57, EINTR = -4;

	public static long stack()
	{
		return MAGIC.rMem64(MAGIC.imageBase - 8);
	}

	@NoInline
	public static long syscall(int number, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0x07042883); //syscall number in a7
		MAGIC.inline32(0x06043503, 0x05043583, 0x04043603); //a, b, c
		MAGIC.inline32(0x03043683, 0x02043703, 0x01043783); //d, e, f
		MAGIC.inline32(0x00000073); //ecall
		MAGIC.inline32(0xFEA43C23); //sd a0,-8(s0)

		return result;
	}

	public static long poll(long descriptors, int count, int timeout)
	{
		long[] timespec = new long[2];
		timespec[0] = timeout / 1000;
		timespec[1] = timeout % 1000 * 1000000L;
		return syscall(73, descriptors, count, timeout < 0 ? 0L : MAGIC.addr(timespec[0]), 0, 0, 0);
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

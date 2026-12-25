package kernel.linux;

import kernel.android.Android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Linux
{
	private static final int CLOSE = 57, EINTR = -4, EXIT = 93, PTHREAD_EXIT = 26;

	public static long stack()
	{
		//Empty argc, argv and environment for the Linux file services.
		return Android.state() + 64;
	}

	@NoInline
	public static long syscall(int number, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0xF9403BA8); //syscall number in x8
		MAGIC.inline32(0xF94033A0, 0xF9402BA1, 0xF94023A2); //a, b, c
		MAGIC.inline32(0xF9401BA3, 0xF94013A4, 0xF9400BA5); //d, e, f
		MAGIC.inline32(0xD4000001); //svc #0
		MAGIC.inline32(0xF81F83A0); //stur x0,[x29,#-8]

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
		if (number == EXIT)
		{
			Android.finish();
			return Android.call(Android.slot(PTHREAD_EXIT), a, 0, 0, 0, 0, 0);
		}

		long result;
		do
		{
			result = syscall(number, a, b, c, 0, 0, 0);
		} while (result == EINTR && number != CLOSE);

		return result;
	}
}

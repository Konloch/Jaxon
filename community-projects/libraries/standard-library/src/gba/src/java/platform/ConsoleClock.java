package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ConsoleClock
{
	private static final int TIMER2 = 0x04000108, TIMER3 = 0x0400010C;
	private static boolean started;
	private static int previous;
	private static long epoch;

	private ConsoleClock()
	{
	}

	static int gettimeofday(int address, int zone)
	{
		throw new UnsupportedOperationException("No real-time clock");
	}

	public static long nanoTime()
	{
		if (!started)
		{
			// Cascade timer 3 from timer 2 at 16,777,216 / 1024 Hz.
			MAGIC.wMem32(TIMER3, 0x00840000);
			MAGIC.wMem32(TIMER2, 0x00830000);
			started = true;
		}

		int high, low;
		do
		{
			high = MAGIC.rMem16(TIMER3) & 0xFFFF;
			low = MAGIC.rMem16(TIMER2) & 0xFFFF;
		}
		while (high != (MAGIC.rMem16(TIMER3) & 0xFFFF));

		if (high < previous)
			epoch += 262144000000000L;

		previous = high;
		return epoch + high * 4000000000L + (low * 1953125L >> 5);
	}
}

package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ConsoleClock
{
	private static int frequency;

	private ConsoleClock()
	{
	}

	@Link
	static native int gettimeofday(int address, int zone);

	@Link
	private static native long OSGetSystemTime();

	@Link
	private static native int OSGetSystemInfo();

	public static long nanoTime()
	{
		// The first field of OSSystemInfo is the bus clock. The time base runs at a quarter of it.
		if (frequency == 0)
			frequency = MAGIC.rMem32(OSGetSystemInfo()) / 4;

		long ticks = OSGetSystemTime();
		return ticks / frequency * 1000000000L + ticks % frequency * 1000000000L / frequency;
	}
}

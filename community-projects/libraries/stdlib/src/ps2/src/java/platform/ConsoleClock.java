package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ConsoleClock
{
	private ConsoleClock()
	{
	}

	@Link
	static native int gettimeofday(int address, int zone);

	@Link
	private static native long GetTimerSystemTime();

	public static long nanoTime()
	{
		// PS2SDK reports 147,456,000 bus ticks per second.
		long ticks = GetTimerSystemTime();
		return ticks / 2304 * 15625 + ticks % 2304 * 15625 / 2304;
	}
}

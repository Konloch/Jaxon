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

	static int gettimeofday(int address, int zone)
	{
		throw new UnsupportedOperationException("No real-time clock");
	}

	@Link
	private static native long get_ticks_us();

	public static long nanoTime()
	{
		return get_ticks_us() * 1000L;
	}
}

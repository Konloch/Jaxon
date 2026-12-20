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
	static native int gettimeofday(long address, long zone);

	@Link
	private static native long svcGetSystemTick();

	public static long nanoTime()
	{
		// The system timer runs at 19.2 MHz. Divide before multiplying to avoid overflow.
		long ticks = svcGetSystemTick();
		return ticks / 12 * 625 + ticks % 12 * 625 / 12;
	}
}

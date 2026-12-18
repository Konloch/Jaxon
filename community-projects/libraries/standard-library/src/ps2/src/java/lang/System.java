package java.lang;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class System
{
	private System()
	{
	}

	@Link
	private static native long GetTimerSystemTime();

	public static long nanoTime()
	{
		// PS2SDK reports 147,456,000 bus ticks per second.
		long ticks = GetTimerSystemTime();
		return ticks / 2304 * 15625 + ticks % 2304 * 15625 / 2304;
	}
}

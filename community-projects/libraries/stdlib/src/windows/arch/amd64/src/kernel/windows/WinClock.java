package kernel.windows;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinClock implements Clock
{
	private static final long FILETIME_UNIX_EPOCH_MILLIS = 11644473600000L;

	@Import("kernel32.dll")
	private static native void GetSystemTimeAsFileTime(long fileTime);

	@Import("kernel32.dll")
	private static native int QueryPerformanceCounter(long counter);

	@Import("kernel32.dll")
	private static native int QueryPerformanceFrequency(long frequency);

	private static long ticksPerSecond;

	@Override
	public long nanoTime()
	{
		if (ticksPerSecond == 0)
		{
			long frequency = 0;

			if (QueryPerformanceFrequency(MAGIC.addr(frequency)) == 0 || frequency <= 0)
				throw new RuntimeException("Could not read Windows counter frequency");

			ticksPerSecond = frequency;
		}

		long ticks = 0;

		if (QueryPerformanceCounter(MAGIC.addr(ticks)) == 0)
			throw new RuntimeException("Could not read Windows performance counter");

		//Scale only the fractional second to avoid overflowing on long uptimes.
		return ticks / ticksPerSecond * 1000000000L + ticks % ticksPerSecond * 1000000000L / ticksPerSecond;
	}

	@Override
	public long currentTimeMillis()
	{
		long fileTime = 0;
		GetSystemTimeAsFileTime(MAGIC.addr(fileTime));

		return fileTime / 10000L - FILETIME_UNIX_EPOCH_MILLIS;
	}
}

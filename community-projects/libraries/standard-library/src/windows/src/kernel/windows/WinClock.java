package kernel.windows;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinClock implements Clock
{
	private static final long FILETIME_UNIX_EPOCH_MILLIS = 11644473600000L;

	private static int GetSystemTimeAsFileTime;
	@SJC.WinDLL
	private static native void GetSystemTimeAsFileTime(int fileTime);

	private static int QueryPerformanceCounter;
	@SJC.WinDLL
	private static native int QueryPerformanceCounter(int counter);

	private static int QueryPerformanceFrequency;
	@SJC.WinDLL
	private static native int QueryPerformanceFrequency(int frequency);

	private static long ticksPerSecond;

	@Override
	public long nanoTime()
	{
		if (ticksPerSecond == 0)
		{
			int kernel = Win32.loadLibrary("kernel32.dll");
			QueryPerformanceCounter = Win32.loadFunction(kernel, "QueryPerformanceCounter");
			QueryPerformanceFrequency = Win32.loadFunction(kernel, "QueryPerformanceFrequency");

			if (QueryPerformanceCounter == 0 || QueryPerformanceFrequency == 0)
				throw new RuntimeException("Windows performance counter unavailable");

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
		if(GetSystemTimeAsFileTime == 0)
		{
			int kernel = Win32.loadLibrary("kernel32.dll");
			GetSystemTimeAsFileTime = Win32.loadFunction(kernel, "GetSystemTimeAsFileTime");
			if(GetSystemTimeAsFileTime == 0)
				throw new RuntimeException("Windows wall clock unavailable");
		}

		long fileTime = 0;
		GetSystemTimeAsFileTime(MAGIC.addr(fileTime));

		return fileTime / 10000L - FILETIME_UNIX_EPOCH_MILLIS;
	}
}

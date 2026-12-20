package java.platform;

import ps1.Video;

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

	public static long nanoTime()
	{
		// PSn00bSDK returns the VBlank counter without waiting when mode is negative.
		return (Video.VSync(-1) & 0xFFFFFFFFL) * 16666667L;
	}
}

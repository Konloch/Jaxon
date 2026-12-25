package kernel.linux;

import java.platform.Clock;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class LinClock implements Clock
{
	private static final int CLOCK_GETTIME = 232, CLOCK_REALTIME = 0, CLOCK_MONOTONIC = 4;
	private final long[] timespec = new long[2];

	@Override
	public long currentTimeMillis()
	{
		return millis(CLOCK_REALTIME);
	}

	@Override
	public long nanoTime()
	{
		if (Linux.call(CLOCK_GETTIME, CLOCK_MONOTONIC, MAGIC.addr(timespec[0]), 0) != 0)
			throw new RuntimeException("Could not read FreeBSD clock");

		if (MAGIC.ptrSize == 4)
			return (int) timespec[0] * 1000000000L + (timespec[0] >>> 32);

		return timespec[0] * 1000000000L + timespec[1];
	}

	public long millis(int clock)
	{
		if (Linux.call(CLOCK_GETTIME, clock, MAGIC.addr(timespec[0]), 0) != 0)
			throw new RuntimeException("Could not read FreeBSD clock");

		if (MAGIC.ptrSize == 4)
			return (int) timespec[0] * 1000L + (timespec[0] >>> 32) / 1000000L;

		return timespec[0] * 1000L + timespec[1] / 1000000L;
	}
}

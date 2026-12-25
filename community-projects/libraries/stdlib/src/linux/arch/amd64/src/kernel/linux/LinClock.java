package kernel.linux;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class LinClock implements Clock
{
	private static final int CLOCK_GETTIME = 228, CLOCK_REALTIME = 0, CLOCK_MONOTONIC = 1;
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
			throw new RuntimeException("Could not read Linux clock");

		return timespec[0] * 1000000000L + timespec[1];
	}

	public long millis(int clock)
	{
		if (Linux.call(CLOCK_GETTIME, clock, MAGIC.addr(timespec[0]), 0) != 0)
			throw new RuntimeException("Could not read Linux clock");

		return timespec[0] * 1000L + timespec[1] / 1000000L;
	}
}

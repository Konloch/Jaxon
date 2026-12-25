package kernel.macos;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class MacClock implements Clock
{
	private static final int CLOCK_REALTIME = 0, CLOCK_MONOTONIC = 6;

	@Override
	public long nanoTime()
	{
		return Darwin.call(Darwin.CLOCK_GETTIME_NSEC_NP, CLOCK_MONOTONIC, 0, 0);
	}

	@Override
	public long currentTimeMillis()
	{
		long nanos = Darwin.call(Darwin.CLOCK_GETTIME_NSEC_NP, CLOCK_REALTIME, 0, 0);
		if(nanos > 0)
			return nanos / 1000000L;

		//Read seconds separately when nanoseconds overflow or libSystem returns zero.
		long[] time = new long[2];
		if((int) Darwin.call(Darwin.CLOCK_GETTIME, CLOCK_REALTIME, MAGIC.addr(time[0]), 0) != 0)
			throw new RuntimeException("Could not read clock");

		return time[0] * 1000 + time[1] / 1000000;
	}
}

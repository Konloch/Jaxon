package kernel.linux;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class LinClock implements Clock
{
	private static final int CLOCK_GETTIME32 = 265, CLOCK_GETTIME64 = 403, ENOSYS = -38;
	private static final int CLOCK_REALTIME = 0, CLOCK_MONOTONIC = 1;

	@Override
	public long currentTimeMillis()
	{
		return readClock(CLOCK_REALTIME);
	}

	@Override
	public long nanoTime()
	{
		return readClock(CLOCK_MONOTONIC);
	}

	private static long readClock(int clock)
	{
		long seconds = 0;
		int nanoseconds = 0;
		int status = readTimespec64(clock, MAGIC.addr(seconds), MAGIC.addr(nanoseconds));

		if (status == ENOSYS)
		{
			long timespec = 0;
			status = readTimespec32(clock, MAGIC.addr(timespec));

			seconds = (int) timespec;
			nanoseconds = (int) (timespec >>> 32);
		}

		if (status != 0)
			throw new RuntimeException("Could not read Linux clock");

		if (clock == CLOCK_MONOTONIC)
			return seconds * 1000000000L + nanoseconds;

		return seconds * 1000L + nanoseconds / 1000000;
	}

	private static int readTimespec64(int clock, int seconds, int nanoseconds)
	{
		int status = 0;

		MAGIC.inline(0x53); // push ebx
		MAGIC.inline(0x83, 0xEC, 0x10); // reserve a 16-byte kernel timespec

		MAGIC.inline(0xB8); MAGIC.inline32(CLOCK_GETTIME64);
		MAGIC.inline(0x8B, 0x5D); MAGIC.inlineOffset(1, clock); // ebx = clock
		MAGIC.inline(0x89, 0xE1); // ecx = esp
		MAGIC.inline(0xCD, 0x80);
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, status);

		MAGIC.inline(0x8B, 0x55); MAGIC.inlineOffset(1, seconds);
		MAGIC.inline(0x8B, 0x04, 0x24, 0x89, 0x02); // seconds, low word
		MAGIC.inline(0x8B, 0x44, 0x24, 0x04, 0x89, 0x42, 0x04); // high word
		MAGIC.inline(0x8B, 0x55); MAGIC.inlineOffset(1, nanoseconds);
		MAGIC.inline(0x8B, 0x44, 0x24, 0x08, 0x89, 0x02); // nanoseconds fit in 32 bits

		MAGIC.inline(0x83, 0xC4, 0x10, 0x5B); // release timespec and restore ebx

		return status;
	}

	private static int readTimespec32(int clock, int timespec)
	{
		int status = 0;

		MAGIC.inline(0x53); // push ebx
		MAGIC.inline(0xB8); MAGIC.inline32(CLOCK_GETTIME32);
		MAGIC.inline(0x8B, 0x5D); MAGIC.inlineOffset(1, clock); // ebx = clock
		MAGIC.inline(0x8B, 0x4D); MAGIC.inlineOffset(1, timespec);
		MAGIC.inline(0xCD, 0x80);

		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, status);
		MAGIC.inline(0x5B); // pop ebx

		return status;
	}
}

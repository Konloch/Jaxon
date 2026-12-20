package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ConsoleClock
{
	private static final int CLOCK_MONOTONIC = 4;
	private static final int[] time = new int[6];

	private ConsoleClock()
	{
	}

	@Link
	static native int gettimeofday(int address, int zone);

	@Link
	private static native int clock_gettime(int clock, int result);

	public static long nanoTime()
	{
		// devkitPPC uses an eight-byte aligned timespec with a 64-bit time_t.
		int address = (MAGIC.addr(time[0]) + 7) & -8;
		if (clock_gettime(CLOCK_MONOTONIC, address) != 0)
			rte.DynamicRuntime.rtError();

		long seconds = ((long) MAGIC.rMem32(address) << 32) | (MAGIC.rMem32(address + 4) & 0xFFFFFFFFL);
		return seconds * 1000000000L + MAGIC.rMem32(address + 8);
	}
}

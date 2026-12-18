package java.lang;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class System
{
	// libctru's SYSCLOCK_ARM11 is 268,111,856 Hz. Scale in blocks of 2^30 ticks.
	private static final long BLOCK_NANOS = 4004827836L;

	private System()
	{
	}

	@Link
	private static native long svcGetSystemTick();

	public static long nanoTime()
	{
		long ticks = svcGetSystemTick();
		return (ticks >>> 30) * BLOCK_NANOS + ((ticks & 0x3FFFFFFFL) * BLOCK_NANOS >>> 30);
	}
}

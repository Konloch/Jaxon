package java.lang;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class System
{
	private static final long[] clock = new long[1];

	private System()
	{
	}

	@Link
	private static native int sceKernelGetSystemTime(int time);

	public static long nanoTime()
	{
		// SceKernelSysClock stores the low and high words of a microsecond counter.
		if (sceKernelGetSystemTime(MAGIC.addr(clock[0])) < 0)
			rte.DynamicRuntime.rtError();

		return clock[0] * 1000L;
	}
}

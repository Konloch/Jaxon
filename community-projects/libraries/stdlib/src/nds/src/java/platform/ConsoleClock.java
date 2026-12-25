package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ConsoleClock
{
	private static boolean started;
	private static int previous;
	private static long nanos;

	private ConsoleClock()
	{
	}

	@Link
	static native int gettimeofday(int address, int zone);

	@Link
	private static native void tickInit();

	// Calico returns a 64-bit counter in r0:r1. Sample the low word at least once per wrap.
	@Link("tickGetCount")
	private static native int ticks();

	public static long nanoTime()
	{
		if (!started)
		{
			tickInit();
			previous = ticks();
			started = true;
		}

		int current = ticks();
		long elapsed = (current - previous) & 0xFFFFFFFFL;
		previous = current;

		// Fixed-point nanoseconds per tick at 33,513,982 / 64 Hz.
		nanos += elapsed * 2002413918L >> 20;
		return nanos;
	}
}

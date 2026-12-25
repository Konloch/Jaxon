package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ConsoleClock
{
	private ConsoleClock()
	{
	}

	@Link
	static native int gettimeofday(int address, int zone);

	@Link
	private static native long sceKernelGetProcessTimeWide();

	public static long nanoTime()
	{
		return sceKernelGetProcessTimeWide() * 1000L;
	}
}

package java.platform;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class ConsoleClock
{
	@Link("consoleTime")
	static native int gettimeofday(long address, long zone);

	@Link("consoleNanos")
	static native long nanoTime();
}

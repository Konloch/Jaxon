package java.platform;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class ConsoleClock
{
	@Link("xboxTime")
	static native int gettimeofday(int address, int zone);

	@Link("xboxNanos")
	static native long nanoTime();
}

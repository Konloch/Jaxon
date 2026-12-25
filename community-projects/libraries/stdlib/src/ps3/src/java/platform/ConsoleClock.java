package java.platform;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class ConsoleClock
{
	@Link("ps3Time")
	static native int gettimeofday(int address, int zone);

	@Link("ps3Nanos")
	static native long nanoTime();
}

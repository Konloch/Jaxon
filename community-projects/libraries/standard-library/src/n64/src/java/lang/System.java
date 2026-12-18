package java.lang;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class System
{
	private System()
	{
	}

	@Link
	private static native long get_ticks_us();

	public static long nanoTime()
	{
		return get_ticks_us() * 1000L;
	}
}

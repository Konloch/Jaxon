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
	private static native long sceKernelGetProcessTimeWide();

	public static long nanoTime()
	{
		return sceKernelGetProcessTimeWide() * 1000L;
	}
}

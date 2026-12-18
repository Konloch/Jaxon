package java.lang;

import ps1.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class System
{
	private System()
	{
	}

	public static long nanoTime()
	{
		// PSn00bSDK returns the VBlank counter without waiting when mode is negative.
		return (Video.VSync(-1) & 0xFFFFFFFFL) * 16666667L;
	}
}

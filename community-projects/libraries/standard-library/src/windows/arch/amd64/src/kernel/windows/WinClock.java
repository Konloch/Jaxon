package kernel.windows;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinClock implements Clock
{
	private static final long FILETIME_UNIX_EPOCH_MILLIS = 11644473600000L;

	private static long GetSystemTimeAsFileTime;
	@SJC.WinDLL
	private static native void GetSystemTimeAsFileTime(long fileTime);

	@Override
	public long currentTimeMillis()
	{
		if(GetSystemTimeAsFileTime == 0)
		{
			long kernel = Win64.loadLibrary("kernel32.dll");
			GetSystemTimeAsFileTime = Win64.loadFunction(kernel, "GetSystemTimeAsFileTime");
			if(GetSystemTimeAsFileTime == 0)
				throw new RuntimeException("Windows wall clock unavailable");
		}

		long fileTime = 0;
		GetSystemTimeAsFileTime(MAGIC.addr(fileTime));

		return fileTime / 10000L - FILETIME_UNIX_EPOCH_MILLIS;
	}
}

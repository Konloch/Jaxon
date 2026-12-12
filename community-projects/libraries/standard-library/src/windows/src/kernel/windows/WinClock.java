package kernel.windows;

import java.platform.Clock;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinClock implements Clock
{
	private static final long FILETIME_UNIX_EPOCH_MILLIS = 11644473600000L;

	private static int GetSystemTimeAsFileTime;
	@SJC.WinDLL
	private static native void GetSystemTimeAsFileTime(int fileTime);

	@Override
	public long currentTimeMillis()
	{
		if(GetSystemTimeAsFileTime == 0)
		{
			int kernel = Win32.loadLibrary("kernel32.dll");
			GetSystemTimeAsFileTime = Win32.loadFunction(kernel, "GetSystemTimeAsFileTime");
			if(GetSystemTimeAsFileTime == 0)
				throw new RuntimeException("Windows wall clock unavailable");
		}

		long fileTime = 0;
		GetSystemTimeAsFileTime(MAGIC.addr(fileTime));

		return fileTime / 10000L - FILETIME_UNIX_EPOCH_MILLIS;
	}
}

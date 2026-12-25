package java.platform;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class WinClipboard
{
	private static final int CF_UNICODETEXT = 13, GMEM_MOVEABLE = 2;

	static boolean open(long window)
	{
		return OpenClipboard(window) != 0;
	}

	static long get()
	{
		return GetClipboardData(CF_UNICODETEXT);
	}

	static boolean set(long memory)
	{
		return SetClipboardData(CF_UNICODETEXT, memory) != 0;
	}

	static long allocate(int size)
	{
		return GlobalAlloc(GMEM_MOVEABLE, size);
	}

	static long size(long memory)
	{
		return GlobalSize(memory);
	}

	static long lock(long memory)
	{
		return GlobalLock(memory);
	}

	static void unlock(long memory)
	{
		GlobalUnlock(memory);
	}

	static void free(long memory)
	{
		GlobalFree(memory);
	}

	static char read(long address)
	{
		return (char) MAGIC.rMem16(address);
	}

	static void write(long address, char c)
	{
		MAGIC.wMem16(address, (short) c);
	}

	@Import("user32.dll")
	private static native int OpenClipboard(long window);

	@Import("user32.dll")
	private static native long GetClipboardData(int format);

	@Import("user32.dll")
	private static native long SetClipboardData(int format, long memory);

	@Import("kernel32.dll")
	private static native long GlobalAlloc(int flags, long size);

	@Import("kernel32.dll")
	private static native long GlobalSize(long memory);

	@Import("kernel32.dll")
	private static native long GlobalLock(long memory);

	@Import("kernel32.dll")
	private static native int GlobalUnlock(long memory);

	@Import("kernel32.dll")
	private static native long GlobalFree(long memory);
}

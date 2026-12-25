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
		return OpenClipboard((int) window) != 0;
	}

	static long get()
	{
		return GetClipboardData(CF_UNICODETEXT) & 0xFFFFFFFFL;
	}

	static boolean set(long memory)
	{
		return SetClipboardData(CF_UNICODETEXT, (int) memory) != 0;
	}

	static long allocate(int size)
	{
		return GlobalAlloc(GMEM_MOVEABLE, size) & 0xFFFFFFFFL;
	}

	static long size(long memory)
	{
		return GlobalSize((int) memory) & 0xFFFFFFFFL;
	}

	static long lock(long memory)
	{
		return GlobalLock((int) memory) & 0xFFFFFFFFL;
	}

	static void unlock(long memory)
	{
		GlobalUnlock((int) memory);
	}

	static void free(long memory)
	{
		GlobalFree((int) memory);
	}

	static char read(long address)
	{
		return (char) MAGIC.rMem16((int) address);
	}

	static void write(long address, char c)
	{
		MAGIC.wMem16((int) address, (short) c);
	}

	@Import("user32.dll")
	private static native int OpenClipboard(int window);

	@Import("user32.dll")
	private static native int GetClipboardData(int format);

	@Import("user32.dll")
	private static native int SetClipboardData(int format, int memory);

	@Import("kernel32.dll")
	private static native int GlobalAlloc(int flags, int size);

	@Import("kernel32.dll")
	private static native int GlobalSize(int memory);

	@Import("kernel32.dll")
	private static native int GlobalLock(int memory);

	@Import("kernel32.dll")
	private static native int GlobalUnlock(int memory);

	@Import("kernel32.dll")
	private static native int GlobalFree(int memory);
}

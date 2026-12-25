package java.awt;

/**
 * @author Konloch
 * @date 12/20/2026
 */
final class WinFont
{
	static long pointer(long value)
	{
		return value;
	}

	@Import("gdi32.dll")
	static native long CreateCompatibleDC(long dc);

	@Import("gdi32.dll")
	static native long CreateBitmap(int width, int height, int planes, int bits, long pixels);

	@Import("gdi32.dll")
	static native long CreateFontIndirectW(long font);

	@Import("gdi32.dll")
	static native long SelectObject(long dc, long object);

	@Import("gdi32.dll")
	static native int PatBlt(long dc, int x, int y, int width, int height, int operation);

	@Import("gdi32.dll")
	static native int TextOutW(long dc, int x, int y, long text, int length);

	@Import("gdi32.dll")
	static native int GetBitmapBits(long bitmap, int count, long pixels);

	@Import("gdi32.dll")
	static native int DeleteDC(long dc);

	@Import("gdi32.dll")
	static native int DeleteObject(long object);
}

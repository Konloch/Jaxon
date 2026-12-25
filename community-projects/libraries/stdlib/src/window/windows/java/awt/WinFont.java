package java.awt;

/**
 * @author Konloch
 * @date 12/20/2026
 */
final class WinFont
{
	static int pointer(long value)
	{
		return (int) value;
	}

	@Import("gdi32.dll")
	static native int CreateCompatibleDC(int dc);

	@Import("gdi32.dll")
	static native int CreateBitmap(int width, int height, int planes, int bits, int pixels);

	@Import("gdi32.dll")
	static native int CreateFontIndirectW(int font);

	@Import("gdi32.dll")
	static native int SelectObject(int dc, int object);

	@Import("gdi32.dll")
	static native int PatBlt(int dc, int x, int y, int width, int height, int operation);

	@Import("gdi32.dll")
	static native int TextOutW(int dc, int x, int y, int text, int length);

	@Import("gdi32.dll")
	static native int GetBitmapBits(int bitmap, int count, int pixels);

	@Import("gdi32.dll")
	static native int DeleteDC(int dc);

	@Import("gdi32.dll")
	static native int DeleteObject(int object);
}

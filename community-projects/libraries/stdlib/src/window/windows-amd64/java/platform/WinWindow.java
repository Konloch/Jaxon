package java.platform;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class WinWindow
{
	private static final int WS_OVERLAPPEDWINDOW = 0x00CF0000;
	private static final int CW_USEDEFAULT = 0x80000000;
	private static final int SRCCOPY = 0x00CC0020;
	private static long instance;
	private static int atom;
	private static int[] bitmap, bounds, point;

	static long window;
	static long[] message;

	static void init(char[] name)
	{
		if (atom != 0)
			return;

		message = new long[6];
		bounds = new int[4];
		point = new int[2];

		// BITMAPINFOHEADER followed by the BI_BITFIELDS masks for RGBA bytes.
		bitmap = new int[13];
		bitmap[0] = 40;
		bitmap[3] = 32 << 16 | 1;
		bitmap[4] = 3;
		bitmap[10] = 0x000000FF;
		bitmap[11] = 0x0000FF00;
		bitmap[12] = 0x00FF0000;

		// Register a native window procedure. Java handles queued input before dispatch.
		instance = GetModuleHandleW(0);

		long[] windowClass = new long[10];
		windowClass[0] = 80;
		windowClass[1] = NativeLibrary.resolve("user32.dll", "DefWindowProcW");
		windowClass[3] = instance;
		windowClass[5] = LoadCursorW(0, 32512);
		windowClass[8] = MAGIC.addr(name[0]);
		atom = RegisterClassExW(MAGIC.addr(windowClass[0])) & 0xFFFF;

		if (atom == 0)
			throw new RuntimeException("Could not register window class");
	}

	private static void adjust(int width, int height)
	{
		bounds[0] = 0;
		bounds[1] = 0;
		bounds[2] = width;
		bounds[3] = height;

		if (AdjustWindowRect(MAGIC.addr(bounds[0]), WS_OVERLAPPEDWINDOW, 0) == 0)
			throw new RuntimeException("Could not calculate window size");
	}

	static long create(char[] caption, int width, int height)
	{
		adjust(width, height);
		long window = CreateWindowExW(0, atom, MAGIC.addr(caption[0]), WS_OVERLAPPEDWINDOW, CW_USEDEFAULT, 0,
				bounds[2] - bounds[0], bounds[3] - bounds[1], 0, 0, instance, 0);

		if (window != 0)
			ShowWindow(window, 5);

		return window;
	}

	static void setTitle(long window, char[] caption)
	{
		SetWindowTextW(window, MAGIC.addr(caption[0]));
	}

	static void resize(long window, int width, int height)
	{
		adjust(width, height);
		SetWindowPos(window, 0, 0, 0, bounds[2] - bounds[0], bounds[3] - bounds[1], 0x16);
	}

	static void destroy(long window)
	{
		DestroyWindow(window);
	}

	static boolean isWindow(long window)
	{
		return IsWindow(window) != 0;
	}

	static boolean focused(long window)
	{
		return window != 0 && GetFocus() == window;
	}

	static void clientSize(long window, int[] rect)
	{
		if (GetClientRect(window, MAGIC.addr(rect[0])) == 0)
		{
			rect[2] = 0;
			rect[3] = 0;
		}
	}

	static boolean peek(long[] message)
	{
		return PeekMessageW(MAGIC.addr(message[0]), 0, 0, 0, 1) != 0;
	}

	static void dispatch(long[] message)
	{
		long address = MAGIC.addr(message[0]);
		TranslateMessage(address);
		DispatchMessageW(address);
	}

	static boolean keyDown(int key)
	{
		return (GetKeyState(key) & 0x8000) != 0;
	}

	static void capture(long window)
	{
		if (window == 0)
			ReleaseCapture();
		else
			SetCapture(window);
	}

	static void wheel(long window, int x, int y, int delta, int modifiers)
	{
		point[0] = x;
		point[1] = y;

		if (ScreenToClient(window, MAGIC.addr(point[0])) != 0)
			WindowSystem.dispatchWheel(point[0], point[1], delta, modifiers);
	}

	static void center(long window, int x, int y)
	{
		point[0] = x;
		point[1] = y;

		if (ClientToScreen(window, MAGIC.addr(point[0])) != 0)
			SetCursorPos(point[0], point[1]);
	}

	static void cursor(boolean visible)
	{
		ShowCursor(visible ? 1 : 0);
	}

	static void sleep(int millis)
	{
		Sleep(millis);
	}

	static void present(long window, int[] pixels, int offset, int width, int height, int destWidth, int destHeight)
	{
		if (width <= 0 || height <= 0 || offset < 0 || offset > pixels.length || height > (pixels.length - offset) / width)
			throw new IndexOutOfBoundsException("Invalid framebuffer range");

		if (window == 0 || destWidth <= 0 || destHeight <= 0)
			return;

		bitmap[1] = width;
		bitmap[2] = -height;

		long dc = GetDC(window);

		try
		{
			if (dc != 0)
				StretchDIBits(dc, 0, 0, destWidth, destHeight, 0, 0, width, height, MAGIC.addr(pixels[offset]), MAGIC.addr(bitmap[0]), 0, SRCCOPY);
		}
		finally
		{
			if (dc != 0)
				ReleaseDC(window, dc);
		}
	}

	@Import("kernel32.dll")
	private static native long GetModuleHandleW(long name);

	@Import("kernel32.dll")
	private static native void Sleep(int millis);

	@Import("user32.dll")
	private static native int RegisterClassExW(long windowClass);

	@Import("user32.dll")
	private static native long LoadCursorW(long module, long name);

	@Import("user32.dll")
	private static native int AdjustWindowRect(long rect, int style, int menu);

	@Import("user32.dll")
	private static native long CreateWindowExW(int extended, long name, long title, int style, int x, int y,
			int width, int height, long parent, long menu, long module, long data);

	@Import("user32.dll")
	private static native int ShowWindow(long window, int command);

	@Import("user32.dll")
	private static native int SetWindowTextW(long window, long title);

	@Import("user32.dll")
	private static native int SetWindowPos(long window, long after, int x, int y, int width, int height, int flags);

	@Import("user32.dll")
	private static native int DestroyWindow(long window);

	@Import("user32.dll")
	private static native int IsWindow(long window);

	@Import("user32.dll")
	private static native long GetFocus();

	@Import("user32.dll")
	private static native int GetClientRect(long window, long rect);

	@Import("user32.dll")
	private static native int PeekMessageW(long message, long window, int min, int max, int remove);

	@Import("user32.dll")
	private static native int TranslateMessage(long message);

	@Import("user32.dll")
	private static native long DispatchMessageW(long message);

	@Import("user32.dll")
	private static native int GetKeyState(int key);

	@Import("user32.dll")
	private static native long SetCapture(long window);

	@Import("user32.dll")
	private static native int ReleaseCapture();

	@Import("user32.dll")
	private static native int ClientToScreen(long window, long point);

	@Import("user32.dll")
	private static native int ScreenToClient(long window, long point);

	@Import("user32.dll")
	private static native int SetCursorPos(int x, int y);

	@Import("user32.dll")
	private static native int ShowCursor(int visible);

	@Import("user32.dll")
	private static native long GetDC(long window);

	@Import("user32.dll")
	private static native int ReleaseDC(long window, long dc);

	@Import("gdi32.dll")
	private static native int StretchDIBits(long dc, int x, int y, int width, int height, int sourceX, int sourceY,
			int sourceWidth, int sourceHeight, long pixels, long info, int usage, int operation);
}

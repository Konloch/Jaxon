package java.platform;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WinWindow
{
	private static final int WS_OVERLAPPEDWINDOW = 0x00CF0000;
	private static final int CW_USEDEFAULT = 0x80000000;
	private static final int SRCCOPY = 0x00CC0020;
	private static int instance, atom;
	private static int[] bitmap, bounds, point;

	private static char[] wide(String text)
	{
		char[] buffer = new char[text.length() + 1];
		text.getChars(0, text.length(), buffer, 0);
		return buffer;
	}

	static void init()
	{
		if (atom != 0)
			return;

		// Register a native window procedure. Java handles queued input before dispatch.
		instance = GetModuleHandleW(0);
		char[] name = wide("JaxonFrame");
		int[] window = new int[12];
		window[0] = 48;
		window[2] = (int) NativeLibrary.resolve("user32.dll", "DefWindowProcW");
		window[5] = instance;
		window[7] = LoadCursorW(0, 32512);
		window[10] = MAGIC.addr(name[0]);
		atom = RegisterClassExW(MAGIC.addr(window[0])) & 0xFFFF;
		if (atom == 0)
			throw new RuntimeException("Could not register window class");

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

	static int create(String title, int width, int height)
	{
		adjust(width, height);
		char[] caption = wide(title);
		int window = CreateWindowExW(0, atom, MAGIC.addr(caption[0]), WS_OVERLAPPEDWINDOW, CW_USEDEFAULT, 0,
				bounds[2] - bounds[0], bounds[3] - bounds[1], 0, 0, instance, 0);

		if (window != 0)
			ShowWindow(window, 5);

		return window;
	}

	static void setTitle(int window, String title)
	{
		char[] caption = wide(title);
		SetWindowTextW(window, MAGIC.addr(caption[0]));
	}

	static void resize(int window, int width, int height)
	{
		adjust(width, height);
		SetWindowPos(window, 0, 0, 0, bounds[2] - bounds[0], bounds[3] - bounds[1], 0x16);
	}

	static void destroy(int window)
	{
		DestroyWindow(window);
	}

	static boolean isWindow(int window)
	{
		return IsWindow(window) != 0;
	}

	static boolean focused(int window)
	{
		return window != 0 && GetFocus() == window;
	}

	static void clientSize(int window, int[] rect)
	{
		if (GetClientRect(window, MAGIC.addr(rect[0])) == 0)
		{
			rect[2] = 0;
			rect[3] = 0;
		}
	}

	static boolean peek(int[] message)
	{
		return PeekMessageW(MAGIC.addr(message[0]), 0, 0, 0, 1) != 0;
	}

	static void dispatch(int[] message)
	{
		int address = MAGIC.addr(message[0]);
		TranslateMessage(address);
		DispatchMessageW(address);
	}

	static boolean keyDown(int key)
	{
		return (GetKeyState(key) & 0x8000) != 0;
	}

	static void capture(int window)
	{
		if (window == 0)
			ReleaseCapture();
		else
			SetCapture(window);
	}

	static void wheel(int window, int x, int y, int steps)
	{
		point[0] = x;
		point[1] = y;

		if (ScreenToClient(window, MAGIC.addr(point[0])) != 0)
			WindowSystem.dispatchWheel(point[0], point[1], steps);
	}

	static void center(int window, int x, int y)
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

	static void present(int window, int[] pixels, int offset, int width, int height, int destWidth, int destHeight)
	{
		if (width <= 0 || height <= 0 || offset < 0 || offset > pixels.length || height > (pixels.length - offset) / width)
			throw new IndexOutOfBoundsException("Invalid framebuffer range");

		if (window == 0 || destWidth <= 0 || destHeight <= 0)
			return;

		bitmap[1] = width;
		bitmap[2] = -height;

		int dc = GetDC(window);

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
	private static native int GetModuleHandleW(int name);

	@Import("kernel32.dll")
	private static native void Sleep(int millis);

	@Import("user32.dll")
	private static native int RegisterClassExW(int windowClass);

	@Import("user32.dll")
	private static native int LoadCursorW(int module, int name);

	@Import("user32.dll")
	private static native int AdjustWindowRect(int rect, int style, int menu);

	@Import("user32.dll")
	private static native int CreateWindowExW(int extended, int name, int title, int style, int x, int y,
			int width, int height, int parent, int menu, int module, int data);

	@Import("user32.dll")
	private static native int ShowWindow(int window, int command);

	@Import("user32.dll")
	private static native int SetWindowTextW(int window, int title);

	@Import("user32.dll")
	private static native int SetWindowPos(int window, int after, int x, int y, int width, int height, int flags);

	@Import("user32.dll")
	private static native int DestroyWindow(int window);

	@Import("user32.dll")
	private static native int IsWindow(int window);

	@Import("user32.dll")
	private static native int GetFocus();

	@Import("user32.dll")
	private static native int GetClientRect(int window, int rect);

	@Import("user32.dll")
	private static native int PeekMessageW(int message, int window, int min, int max, int remove);

	@Import("user32.dll")
	private static native int TranslateMessage(int message);

	@Import("user32.dll")
	private static native int DispatchMessageW(int message);

	@Import("user32.dll")
	private static native int GetKeyState(int key);

	@Import("user32.dll")
	private static native int SetCapture(int window);

	@Import("user32.dll")
	private static native int ReleaseCapture();

	@Import("user32.dll")
	private static native int ClientToScreen(int window, int point);

	@Import("user32.dll")
	private static native int ScreenToClient(int window, int point);

	@Import("user32.dll")
	private static native int SetCursorPos(int x, int y);

	@Import("user32.dll")
	private static native int ShowCursor(int visible);

	@Import("user32.dll")
	private static native int GetDC(int window);

	@Import("user32.dll")
	private static native int ReleaseDC(int window, int dc);

	@Import("gdi32.dll")
	private static native int StretchDIBits(int dc, int x, int y, int width, int height, int sourceX, int sourceY,
			int sourceWidth, int sourceHeight, int pixels, int info, int usage, int operation);
}

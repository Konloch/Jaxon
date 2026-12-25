package java.platform;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class LinWindow
{
	static final int POSITION = 16, STATE = 20, CROSSING_STATE = 24, SIZE = 14;
	private static final int Z_PIXMAP = 2, GRAB_MODE_ASYNC = 1;
	private static final int POINTER_MASK = 4 | 8 | 64;
	private static final int EVENT_MASK = 1 | 2 | POINTER_MASK | 16 | 32 | 1 << 17 | 1 << 21;
	static long display, window;
	private static long gc, protocol, delete;
	private static long image, buffer;
	private static int screen, width, height;

	static void open(String title, int w, int h)
	{
		display = XOpenDisplay(0);
		if (display == 0)
			throw new RuntimeException("Could not open the X11 display");

		try
		{
			screen = XDefaultScreen(display);
			gc = XDefaultGC(display, screen);
			window = XCreateSimpleWindow(display, XDefaultRootWindow(display), 0, 0, w, h, 0, 0, 0);
			if (window == 0)
				throw new RuntimeException("Could not create the X11 window");

			byte[] protocols = MAGIC.toByteArray("WM_PROTOCOLS", true);
			byte[] close = MAGIC.toByteArray("WM_DELETE_WINDOW", true);
			protocol = XInternAtom(display, MAGIC.addr(protocols[0]), 0);
			delete = XInternAtom(display, MAGIC.addr(close[0]), 0);
			XSetWMProtocols(display, window, MAGIC.addr(delete), 1);

			int supported = 0;
			XkbSetDetectableAutoRepeat(display, 1, MAGIC.addr(supported));
			setTitle(title);
			XSelectInput(display, window, EVENT_MASK);
			XMapWindow(display, window);
			XFlush(display);
		}
		catch (RuntimeException e)
		{
			close();
			throw e;
		}
	}

	static void close()
	{
		if (image != 0)
			XDestroyImage(image);

		if (display != 0)
			XCloseDisplay(display);

		image = 0;
		display = 0;
		window = 0;
	}

	static void setTitle(String title)
	{
		byte[] caption = (title + (char) 0).toByteArray();
		XStoreName(display, window, MAGIC.addr(caption[0]));
	}

	static void resize(int w, int h)
	{
		XResizeWindow(display, window, w, h);
		XFlush(display);
	}

	static boolean poll(int[] event)
	{
		if (XPending(display) == 0)
			return false;

		XNextEvent(display, MAGIC.addr(event[0]));
		return true;
	}

	static boolean closing(int[] event)
	{
		return MAGIC.rMem64(MAGIC.addr(event[10])) == protocol && event[12] == 32 && MAGIC.rMem64(MAGIC.addr(event[14])) == delete;
	}

	static int symbol(int[] event)
	{
		return (int) XLookupKeysym(MAGIC.addr(event[0]), 0);
	}

	static int character(int[] event)
	{
		byte value = 0;
		return XLookupString(MAGIC.addr(event[0]), MAGIC.addr(value), 1, 0, 0) == 1 ? value & 255 : -1;
	}

	static boolean grab(boolean lock)
	{
		if (lock)
			return XGrabPointer(display, window, 0, POINTER_MASK, GRAB_MODE_ASYNC, GRAB_MODE_ASYNC, window, 0, 0) == 0;

		XUngrabPointer(display, 0);
		return false;
	}

	static void center(int x, int y)
	{
		XWarpPointer(display, 0, window, 0, 0, 0, 0, x, y);
	}

	private static void createImage(int w, int h)
	{
		if (w <= 0 || h <= 0 || w > 32767 || h > 32767 || w > 0x1FFFFFFF / h)
			throw new IllegalArgumentException("Invalid X11 image size");

		int depth = XDefaultDepth(display, screen);
		if (depth != 24 && depth != 32)
			throw new RuntimeException("Expected a 24 or 32 bit X11 display");

		// XDestroyImage owns and frees the pixel buffer, including on resize.
		long data = malloc(w * h * 4);
		if (data == 0)
			throw new RuntimeException("Could not allocate the X11 framebuffer");

		long next = XCreateImage(display, XDefaultVisual(display, screen), depth, Z_PIXMAP, 0, data, w, h, 32, w * 4);
		if (next == 0)
		{
			free(data);
			throw new RuntimeException("Could not create the X11 image");
		}

		if (image != 0)
			XDestroyImage(image);

		image = next;
		buffer = data;
		width = w;
		height = h;
	}

	static void present(int[] pixels, int offset, int w, int h, int targetWidth, int targetHeight)
	{
		if (image == 0 || width != targetWidth || height != targetHeight)
			createImage(targetWidth, targetHeight);

		// Convert the shared ABGR surface to the default X11 TrueColor pixel order.
		long dest = buffer;
		for (int y = 0; y < height; y++)
		{
			int row = offset + y * h / height * w;
			for (int x = 0; x < width; x++)
			{
				int color = pixels[row + (width == w ? x : x * w / width)];
				MAGIC.wMem32(dest, (color & 255) << 16 | color & 0xFF00 | color >> 16 & 255);
				dest += 4;
			}
		}

		XPutImage(display, window, gc, image, 0, 0, 0, 0, width, height);
		XFlush(display);
	}

	static void sleep(int microseconds)
	{
		if (microseconds > 0)
			usleep(microseconds);
	}

	@Import("libX11.so.6")
	private static native long XOpenDisplay(long name);

	@Import("libX11.so.6")
	private static native int XCloseDisplay(long display);

	@Import("libX11.so.6")
	private static native int XDefaultScreen(long display);

	@Import("libX11.so.6")
	private static native long XDefaultRootWindow(long display);

	@Import("libX11.so.6")
	private static native int XDefaultDepth(long display, int screen);

	@Import("libX11.so.6")
	private static native long XDefaultVisual(long display, int screen);

	@Import("libX11.so.6")
	private static native long XDefaultGC(long display, int screen);

	@Import("libX11.so.6")
	private static native long XCreateSimpleWindow(long display, long parent, int x, int y, int width, int height,
			int borderWidth, long border, long background);

	@Import("libX11.so.6")
	private static native long XInternAtom(long display, long name, int onlyIfExists);

	@Import("libX11.so.6")
	private static native int XSetWMProtocols(long display, long window, long protocols, int count);

	@Import("libX11.so.6")
	private static native int XStoreName(long display, long window, long title);

	@Import("libX11.so.6")
	private static native int XSelectInput(long display, long window, long mask);

	@Import("libX11.so.6")
	private static native int XMapWindow(long display, long window);

	@Import("libX11.so.6")
	private static native int XResizeWindow(long display, long window, int width, int height);

	@Import("libX11.so.6")
	private static native int XPending(long display);

	@Import("libX11.so.6")
	private static native int XNextEvent(long display, long event);

	@Import("libX11.so.6")
	private static native long XLookupKeysym(long event, int index);

	@Import("libX11.so.6")
	private static native int XLookupString(long event, long buffer, int length, long symbol, long status);

	@Import("libX11.so.6")
	private static native int XkbSetDetectableAutoRepeat(long display, int enabled, long supported);

	@Import("libX11.so.6")
	private static native int XWarpPointer(long display, long source, long target, int sourceX, int sourceY,
			int width, int height, int x, int y);

	@Import("libX11.so.6")
	private static native int XGrabPointer(long display, long window, int ownerEvents, int mask, int pointerMode,
			int keyboardMode, long confineTo, long cursor, long time);

	@Import("libX11.so.6")
	private static native int XUngrabPointer(long display, long time);

	@Import("libX11.so.6")
	private static native long XCreateImage(long display, long visual, int depth, int format, int offset,
			long data, int width, int height, int pad, int stride);

	@Import("libX11.so.6")
	private static native int XDestroyImage(long image);

	@Import("libX11.so.6")
	private static native int XPutImage(long display, long window, long gc, long image, int sourceX, int sourceY,
			int x, int y, int width, int height);

	@Import("libX11.so.6")
	private static native int XFlush(long display);

	@Import("libc.so.6")
	private static native long malloc(long size);

	@Import("libc.so.6")
	private static native void free(long address);

	@Import("libc.so.6")
	private static native int usleep(int microseconds);
}

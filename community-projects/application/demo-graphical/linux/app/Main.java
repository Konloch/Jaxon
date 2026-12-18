package app;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main
{
	private static final int BUTTON_PRESS = 4, CLIENT_MESSAGE = 33, BUTTON_PRESS_MASK = 4;

	public static void main(String[] args)
	{
		int display = XOpenDisplay(0);
		if (display == 0)
		{
			System.out.println("Could not open the X11 display");
			return;
		}

		try
		{
			open(display);
		}
		finally
		{
			XCloseDisplay(display);
		}
	}

	private static void open(int display)
	{
		int window = XCreateSimpleWindow(display, XDefaultRootWindow(display), 0, 0, Demo.WIDTH, Demo.HEIGHT, 0, 0, Demo.BACKGROUND);
		if (window == 0)
			throw new RuntimeException("Could not create the X11 window");

		byte[] title = (Demo.TITLE + (char) 0).toByteArray();
		byte[] protocol = MAGIC.toByteArray("WM_DELETE_WINDOW", true);
		int[] close = new int[1];
		close[0] = XInternAtom(display, MAGIC.addr(protocol[0]), 0);
		XSetWMProtocols(display, window, MAGIC.addr(close[0]), 1);
		XStoreName(display, window, MAGIC.addr(title[0]));
		XSelectInput(display, window, BUTTON_PRESS_MASK);
		XMapWindow(display, window);

		// XEvent occupies 24 longs. ClientMessage data starts at word seven on x86.
		int[] event = new int[24];
		while (true)
		{
			XNextEvent(display, MAGIC.addr(event[0]));

			if (event[0] == BUTTON_PRESS || event[0] == CLIENT_MESSAGE && event[7] == close[0])
				return;
		}
	}

	@Import("libX11.so.6")
	private static native int XOpenDisplay(int name);

	@Import("libX11.so.6")
	private static native int XCloseDisplay(int display);

	@Import("libX11.so.6")
	private static native int XDefaultRootWindow(int display);

	@Import("libX11.so.6")
	private static native int XCreateSimpleWindow(int display, int parent, int x, int y, int width, int height, int borderWidth, int border, int background);

	@Import("libX11.so.6")
	private static native int XInternAtom(int display, int name, int onlyIfExists);

	@Import("libX11.so.6")
	private static native int XSetWMProtocols(int display, int window, int protocols, int count);

	@Import("libX11.so.6")
	private static native int XStoreName(int display, int window, int title);

	@Import("libX11.so.6")
	private static native int XSelectInput(int display, int window, int mask);

	@Import("libX11.so.6")
	private static native int XMapWindow(int display, int window);

	@Import("libX11.so.6")
	private static native int XNextEvent(int display, int event);
}

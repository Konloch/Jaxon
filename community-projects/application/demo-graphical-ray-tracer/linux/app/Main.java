package app;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main
{
	private static final int BUTTON_PRESS = 4, EXPOSE = 12, CLIENT_MESSAGE = 33;
	private static final int BUTTON_PRESS_MASK = 4, EXPOSURE_MASK = 0x8000, Z_PIXMAP = 2;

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
		int screen = XDefaultScreen(display);
		int depth = XDefaultDepth(display, screen);
		if (depth != 24 && depth != 32)
			throw new RuntimeException("Expected a 24 or 32 bit X11 display");

		int window = XCreateSimpleWindow(display, XDefaultRootWindow(display), 0, 0, Renderer.WIDTH, Renderer.HEIGHT, 0, 0, 0);
		if (window == 0)
			throw new RuntimeException("Could not create the X11 window");

		byte[] title = MAGIC.toByteArray("Jaxon Ray Tracer", true);
		byte[] protocol = MAGIC.toByteArray("WM_DELETE_WINDOW", true);
		int[] close = new int[1];
		close[0] = XInternAtom(display, MAGIC.addr(protocol[0]), 0);
		XSetWMProtocols(display, window, MAGIC.addr(close[0]), 1);
		XStoreName(display, window, MAGIC.addr(title[0]));
		XSelectInput(display, window, EXPOSURE_MASK | BUTTON_PRESS_MASK);
		XMapWindow(display, window);

		Renderer renderer = new Renderer();
		int visual = XDefaultVisual(display, screen);
		int image = XCreateImage(display, visual, depth, Z_PIXMAP, 0, MAGIC.addr(renderer.pixels[0]), Renderer.WIDTH, Renderer.HEIGHT, 32, Renderer.WIDTH * 4);
		if (image == 0)
			throw new RuntimeException("Could not create the X11 image");

		try
		{
			run(display, window, XDefaultGC(display, screen), image, close[0], renderer);
		}
		finally
		{
			// The pixel array belongs to Java. Only free the XImage structure.
			XFree(image);
		}
	}

	private static void run(int display, int window, int gc, int image, int close, Renderer renderer)
	{
		// XEvent occupies 24 longs on X11. ClientMessage data starts at word seven on x86.
		int[] event = new int[24];
		int lines = 0;
		while (true)
		{
			if (lines < Renderer.HEIGHT && XPending(display) == 0)
			{
				renderer.renderLine();
				XPutImage(display, window, gc, image, 0, lines, 0, lines, Renderer.WIDTH, 1);
				lines++;
				continue;
			}

			XNextEvent(display, MAGIC.addr(event[0]));

			if (event[0] == BUTTON_PRESS || event[0] == CLIENT_MESSAGE && event[7] == close)
				return;

			if (event[0] == EXPOSE && lines > 0)
				XPutImage(display, window, gc, image, 0, 0, 0, 0, Renderer.WIDTH, lines);
		}
	}

	@Import("libX11.so.6")
	private static native int XOpenDisplay(int name);

	@Import("libX11.so.6")
	private static native int XCloseDisplay(int display);

	@Import("libX11.so.6")
	private static native int XDefaultScreen(int display);

	@Import("libX11.so.6")
	private static native int XDefaultDepth(int display, int screen);

	@Import("libX11.so.6")
	private static native int XDefaultRootWindow(int display);

	@Import("libX11.so.6")
	private static native int XDefaultVisual(int display, int screen);

	@Import("libX11.so.6")
	private static native int XDefaultGC(int display, int screen);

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
	private static native int XCreateImage(int display, int visual, int depth, int format, int offset, int data, int width, int height, int pad, int stride);

	@Import("libX11.so.6")
	private static native int XPending(int display);

	@Import("libX11.so.6")
	private static native int XNextEvent(int display, int event);

	@Import("libX11.so.6")
	private static native int XPutImage(int display, int window, int gc, int image, int srcX, int srcY, int x, int y, int width, int height);

	@Import("libX11.so.6")
	private static native int XFree(int address);
}

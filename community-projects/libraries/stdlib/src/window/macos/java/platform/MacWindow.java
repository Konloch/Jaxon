package java.platform;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class MacWindow
{
	private static final int STYLE = 15, BUFFERED = 2, SCALE_AXES_INDEPENDENTLY = 1;
	private static final int ALPHA_NONE_SKIP_LAST = 5;
	private static byte[] name;
	private static double[] rect;
	private static long[] words;
	private static long context;
	private static int width, height;

	static long app, window, view;

	static long symbol(String name)
	{
		return NativeLibrary.resolve("/System/Library/Frameworks/Foundation.framework/Foundation", name);
	}

	private static long ascii(String text)
	{
		int length = text.length();

		if (name == null || name.length <= length)
			name = new byte[length < 128 ? 128 : length + 1];

		for (int i = 0; i < length; i++)
			name[i] = (byte) text.charAt(i);

		name[length] = 0;
		return MAGIC.addr(name[0]);
	}

	static long type(String name)
	{
		long value = objc_getClass(ascii(name));

		if (value == 0)
			throw new RuntimeException("Missing Cocoa class " + name);

		return value;
	}

	static long send(long object, String selector)
	{
		return send(object, selector, 0, 0, 0, 0);
	}

	static long send(long object, String selector, long a)
	{
		return send(object, selector, a, 0, 0, 0);
	}

	static long send(long object, String selector, long a, long b)
	{
		return send(object, selector, a, b, 0, 0);
	}

	static long send(long object, String selector, long a, long b, long c)
	{
		return send(object, selector, a, b, c, 0);
	}

	static long send(long object, String selector, long a, long b, long c, long d)
	{
		return objc_msgSend(object, sel_registerName(ascii(selector)), a, b, c, d);
	}

	// NSInvocation handles CGFloat and structure registers on both Darwin ABIs.
	static long invocation(long object, String selector)
	{
		long method = sel_registerName(ascii(selector));
		long signature = send(object, "methodSignatureForSelector:", method);

		if (signature == 0)
			throw new RuntimeException("Missing Cocoa method " + selector);

		long call = send(type("NSInvocation"), "invocationWithMethodSignature:", signature);
		send(call, "setTarget:", object);
		send(call, "setSelector:", method);
		return call;
	}

	static void result(long object, String selector, long address)
	{
		long call = invocation(object, selector);
		send(call, "invoke");
		send(call, "getReturnValue:", address);
	}

	static long pool()
	{
		return send(send(type("NSAutoreleasePool"), "alloc"), "init");
	}

	static void drain(long pool)
	{
		send(pool, "drain");
	}

	static void open(String title, int w, int h)
	{
		if (app == 0)
			NativeLibrary.resolve("/System/Library/Frameworks/AppKit.framework/AppKit", "NSApp");

		long pool = pool();

		try
		{
			if (app == 0)
			{
				app = send(type("NSApplication"), "sharedApplication");
				send(app, "setActivationPolicy:", 0);
				send(app, "finishLaunching");
				rect = new double[4];
				words = new long[4];
			}

			rect[2] = w;
			rect[3] = h;
			words[0] = STYLE;
			words[1] = BUFFERED;
			words[2] = 0;

			long call = invocation(send(type("NSWindow"), "alloc"), "initWithContentRect:styleMask:backing:defer:");
			send(call, "setArgument:atIndex:", MAGIC.addr(rect[0]), 2);
			send(call, "setArgument:atIndex:", MAGIC.addr(words[0]), 3);
			send(call, "setArgument:atIndex:", MAGIC.addr(words[1]), 4);
			send(call, "setArgument:atIndex:", MAGIC.addr(words[2]), 5);
			send(call, "invoke");
			send(call, "getReturnValue:", MAGIC.addr(words[3]));
			window = words[3];

			if (window == 0)
				throw new RuntimeException("Could not create Cocoa window");

			send(window, "setReleasedWhenClosed:", 0);
			view = send(send(type("NSImageView"), "alloc"), "init");

			if (view == 0)
				throw new RuntimeException("Could not create Cocoa image view");

			send(view, "setImageScaling:", SCALE_AXES_INDEPENDENTLY);
			send(window, "setContentView:", view);
			send(view, "release");
			setTitle(title);
			send(window, "center");
			send(window, "makeKeyAndOrderFront:", 0);
			send(app, "activateIgnoringOtherApps:", 1);
		}
		catch (RuntimeException e)
		{
			if (window != 0)
				close();

			throw e;
		}
		finally
		{
			drain(pool);
		}
	}

	static void setTitle(String title)
	{
		int length = title.length();
		char[] caption = new char[length + 1];
		title.getChars(0, length, caption, 0);
		long pool = pool();

		try
		{
			long text = send(type("NSString"), "stringWithCharacters:length:", MAGIC.addr(caption[0]), length);
			send(window, "setTitle:", text);
		}
		finally
		{
			drain(pool);
		}
	}

	static void resize(int w, int h)
	{
		long pool = pool();

		try
		{
			rect[2] = w;
			rect[3] = h;
			long call = invocation(window, "setContentSize:");
			send(call, "setArgument:atIndex:", MAGIC.addr(rect[2]), 2);
			send(call, "invoke");
		}
		finally
		{
			drain(pool);
		}
	}

	static void close()
	{
		long pool = pool();

		try
		{
			send(window, "close");
			send(window, "release");
			window = view = 0;

			if (context != 0)
			{
				CGContextRelease(context);
				context = 0;
			}
		}
		finally
		{
			drain(pool);
		}
	}

	private static void createImage(int w, int h)
	{
		long space = CGColorSpaceCreateDeviceRGB();

		try
		{
			if (space == 0)
				throw new RuntimeException("Could not create Cocoa color space");

			long next = CGBitmapContextCreate(0, w, h, 8, w * 4L, space, ALPHA_NONE_SKIP_LAST);

			if (next == 0)
				throw new RuntimeException("Could not create Cocoa framebuffer");

			if (context != 0)
				CGContextRelease(context);

			context = next;
			width = w;
			height = h;
		}
		finally
		{
			if (space != 0)
				CGColorSpaceRelease(space);
		}
	}

	static void present(int[] pixels, int offset, int w, int h)
	{
		if (context == 0 || width != w || height != h)
			createImage(w, h);

		// The ABGR surface is already RGBA in memory. AppKit retains the snapshot.
		memcpy(CGBitmapContextGetData(context), MAGIC.addr(pixels[offset]), w * 4L * h);
		long pool = pool();

		try
		{
			words[0] = CGBitmapContextCreateImage(context);

			try
			{
				if (words[0] == 0)
					throw new RuntimeException("Could not snapshot Cocoa framebuffer");

				long call = invocation(send(type("NSImage"), "alloc"), "initWithCGImage:size:");
				send(call, "setArgument:atIndex:", MAGIC.addr(words[0]), 2);
				send(call, "setArgument:atIndex:", MAGIC.addr(rect[0]), 3);
				send(call, "invoke");
				send(call, "getReturnValue:", MAGIC.addr(words[1]));

				if (words[1] == 0)
					throw new RuntimeException("Could not create Cocoa image");

				send(view, "setImage:", words[1]);
				send(words[1], "release");
				send(window, "displayIfNeeded");
			}
			finally
			{
				if (words[0] != 0)
					CGImageRelease(words[0]);
			}
		}
		finally
		{
			drain(pool);
		}
	}

	static boolean associate(boolean enabled)
	{
		return CGAssociateMouseAndMouseCursorPosition(enabled ? 1 : 0) == 0;
	}

	static void sleep(int microseconds)
	{
		if (microseconds > 0)
			usleep(microseconds);
	}

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long objc_getClass(long name);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long sel_registerName(long name);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long objc_msgSend(long object, long selector, long a, long b, long c, long d);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGColorSpaceCreateDeviceRGB();

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native void CGColorSpaceRelease(long space);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGBitmapContextCreate(long data, long width, long height, long bits, long stride,
			long space, int format);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGBitmapContextGetData(long context);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native long CGBitmapContextCreateImage(long context);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native void CGContextRelease(long context);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native void CGImageRelease(long image);

	@Import("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
	private static native int CGAssociateMouseAndMouseCursorPosition(int enabled);

	@Import("/usr/lib/libSystem.B.dylib")
	static native long memcpy(long destination, long source, long size);

	@Import("/usr/lib/libSystem.B.dylib")
	private static native int usleep(int microseconds);
}

package java.platform;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class MetalWindow
{
	static long type(String name)
	{
		return IOS.type(name);
	}

	static long string(String value)
	{
		return IOS.string(value);
	}

	static long send(long object, String name)
	{
		return IOS.send(object, name);
	}

	static long send(long object, String name, long value)
	{
		return IOS.send(object, name, value);
	}

	static long send(long object, String name, long a, long b)
	{
		return IOS.send(object, name, a, b);
	}

	static long send(long object, String name, long a, long b, long c)
	{
		return IOS.send(object, name, a, b, c);
	}

	static void invoke(long object, String selector, long argument, long address)
	{
		WindowBackend.invoke(object, selector, argument, address);
	}

	static long view()
	{
		return WindowBackend.view;
	}

	static boolean attach(long layer)
	{
		long parent = IOS.send(WindowBackend.view, "layer");

		if (parent == 0)
			return false;

		IOS.send(parent, "addSublayer:", layer);
		return true;
	}

	static void bounds(double[] bounds)
	{
		WindowBackend.result(WindowBackend.view, "bounds", 0, MAGIC.addr(bounds[0]));
	}

	static int width()
	{
		return WindowBackend.width;
	}

	static int height()
	{
		return WindowBackend.height;
	}

	static void present(int[] pixels, int w, int h)
	{
		IosSurface.present(WindowBackend.view, pixels, 0, w, h, WindowBackend.width, WindowBackend.height);
	}

	static long memcpy(long destination, long source, long size)
	{
		return IosSurface.memcpy(destination, source, size);
	}
}

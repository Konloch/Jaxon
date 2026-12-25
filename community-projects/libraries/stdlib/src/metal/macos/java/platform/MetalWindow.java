package java.platform;

/**
 * @author Konloch
 * @date 12/22/2026
 */
final class MetalWindow extends MacWindow
{
	static long type(String name)
	{
		if (name.equals("CAMetalLayer"))
			NativeLibrary.resolve("/System/Library/Frameworks/QuartzCore.framework/QuartzCore", "kCAGravityCenter");

		return MacWindow.type(name);
	}

	static long string(String value)
	{
		int length = value.length();
		char[] text = new char[length + 1];
		value.getChars(0, length, text, 0);
		return send(type("NSString"), "stringWithCharacters:length:", MAGIC.addr(text[0]), length);
	}

	static void invoke(long object, String selector, long argument, long address)
	{
		long call = invocation(object, selector);

		if (argument != 0)
			send(call, "setArgument:atIndex:", argument, 2);

		send(call, "invoke");

		if (address != 0)
			send(call, "getReturnValue:", address);
	}

	static long view()
	{
		return MacWindow.view;
	}

	static boolean attach(long layer)
	{
		send(MacWindow.view, "setWantsLayer:", 1);
		long parent = send(MacWindow.view, "layer");

		if (parent == 0)
			return false;

		send(parent, "addSublayer:", layer);
		return true;
	}

	static void bounds(double[] bounds)
	{
		result(MacWindow.view, "bounds", MAGIC.addr(bounds[0]));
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
		MacWindow.present(pixels, 0, w, h);
	}
}

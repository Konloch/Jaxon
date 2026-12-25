package java.platform;

import rte.WasmHost;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WindowBackend
{
	@Import("awt")
	private static native boolean open(int width, int height);

	@Import("awt")
	private static native void titleChar(int character);

	@Import("awt")
	private static native void present(long address, int width, int height);

	@Import("awt")
	static native void resize(int width, int height);

	@Import("awt")
	static native void close();

	@Import("awt")
	private static native void start();

	@Import("input")
	private static native void requestFocus();

	@Import("input")
	static native void setPointerLock(boolean lock);

	static void setKeyboardVisible(boolean visible)
	{
		// The browser manages the virtual keyboard for editable elements.
	}

	static void open(String title, int width, int height)
	{
		if (!open(width, height))
			throw new RuntimeException("Could not open the browser canvas");

		setTitle(title);
	}

	static void run()
	{
		requestFocus();

		if (WindowSystem.isOpen())
			start();
	}

	static void setTitle(String title)
	{
		for (int i = 0; i < title.length(); i++)
			titleChar(title.charAt(i));

		titleChar(-1);
	}

	static void present(int[] rgba, int offset, int width, int height)
	{
		long address = WasmHost.__jaxon_data(rgba);

		if (MAGIC.ptrSize == 4)
			address &= 0xFFFFFFFFL;

		present(address + offset * 4L, width, height);
	}

	@Export
	public static void awtFrame()
	{
		WindowSystem.dispatchFrame();
	}

	@Export
	public static boolean awtKey(int id, int code, int character, int modifiers)
	{
		return WindowSystem.dispatchKey(id, code, character, modifiers);
	}

	@Export
	public static boolean awtWheel(int x, int y, int steps)
	{
		return WindowSystem.dispatchWheel(x, y, steps);
	}

	@Export
	public static boolean awtWheelDelta(int x, int y, int delta, int modifiers)
	{
		return WindowSystem.dispatchWheel(x, y, delta, modifiers);
	}

	@Export
	public static void awtTouch(int id, int pointerId, int x, int y)
	{
		WindowSystem.dispatchTouch(id, pointerId, x, y);
	}

	@Export
	public static void awtMouse(int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		WindowSystem.dispatchMouse(id, x, y, button, modifiers, dx, dy);
	}

	@Export
	public static void awtClose()
	{
		WindowSystem.dispatchClose();
	}

	@Export
	public static void awtResize(int width, int height)
	{
		WindowSystem.dispatchResize(width, height);
	}

	@Export
	public static void awtFocus(boolean focused)
	{
		WindowSystem.dispatchFocus(focused);
	}
}

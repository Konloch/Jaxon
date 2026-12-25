package java.platform;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WindowBackend extends WinWindow
{
	private static final int WM_CLOSE = 0x10, WM_QUIT = 0x12;
	private static final int WM_KEYDOWN = 0x100, WM_KEYUP = 0x101, WM_CHAR = 0x102;
	private static final int WM_SYSKEYDOWN = 0x104, WM_SYSKEYUP = 0x105;
	private static final int WM_MOUSEMOVE = 0x200, WM_LBUTTONDOWN = 0x201, WM_LBUTTONUP = 0x202;
	private static final int WM_RBUTTONDOWN = 0x204, WM_RBUTTONUP = 0x205;
	private static final int WM_MBUTTONDOWN = 0x207, WM_MBUTTONUP = 0x208;
	private static final int WM_MOUSEWHEEL = 0x20A;

	private static int width, height, buttons, generation;
	private static int[] rect;
	private static char[] caption;
	private static boolean focused, locked;

	static long handle()
	{
		return window;
	}

	private static char[] wide(String text)
	{
		int length = text.length();

		if (caption == null || caption.length <= length)
			caption = new char[length < 256 ? 256 : length * 2];

		text.getChars(0, length, caption, 0);
		caption[length] = 0;
		return caption;
	}

	static void open(String title, int w, int h)
	{
		WinWindow.init(wide("JaxonFrame"));

		if (rect == null)
			rect = new int[4];

		window = WinWindow.create(wide(title), w, h);

		if (window == 0)
			throw new RuntimeException("Could not create Windows frame");

		width = w;
		height = h;
	}

	static void close()
	{
		setPointerLock(false);

		if (buttons != 0)
			WinWindow.capture(0);

		if (window != 0 && WinWindow.isWindow(window))
			WinWindow.destroy(window);

		window = 0;
		generation++;
		buttons = 0;
		focused = false;
	}

	static void setTitle(String title)
	{
		WinWindow.setTitle(window, wide(title));
	}

	static void resize(int w, int h)
	{
		WinWindow.resize(window, w, h);
	}

	static void present(int[] pixels, int offset, int w, int h)
	{
		if (width > 0 && height > 0)
			WinWindow.present(window, pixels, offset, w, h, width, height);
	}

	static void setKeyboardVisible(boolean visible)
	{
		// The desktop manages its own keyboard.
	}

	static void setPointerLock(boolean lock)
	{
		if (locked == lock || lock && !WinWindow.focused(window))
			return;

		locked = lock;
		WinWindow.cursor(!lock);

		if (lock)
			WinWindow.center(window, width / 2, height / 2);
	}

	private static int modifiers()
	{
		int flags = buttons;

		if (WinWindow.keyDown(0x10))
			flags |= InputEvent.SHIFT_DOWN_MASK;

		if (WinWindow.keyDown(0x11))
			flags |= InputEvent.CTRL_DOWN_MASK;

		if (WinWindow.keyDown(0x12))
			flags |= InputEvent.ALT_DOWN_MASK;

		if (WinWindow.keyDown(0x5B) || WinWindow.keyDown(0x5C))
			flags |= InputEvent.META_DOWN_MASK;

		return flags;
	}

	private static int keyCode(int key)
	{
		switch (key)
		{
			case 0x0D:
				return KeyEvent.VK_ENTER;
			case 0x2C:
				return KeyEvent.VK_PRINTSCREEN;
			case 0x2D:
				return KeyEvent.VK_INSERT;
			case 0x2E:
				return KeyEvent.VK_DELETE;
			case 0x2F:
				return KeyEvent.VK_HELP;
			case 0x5B:
			case 0x5C:
				return KeyEvent.VK_WINDOWS;
			case 0x5D:
				return KeyEvent.VK_CONTEXT_MENU;
			case 0xBA:
				return KeyEvent.VK_SEMICOLON;
			case 0xBB:
				return KeyEvent.VK_EQUALS;
			case 0xBC:
				return KeyEvent.VK_COMMA;
			case 0xBD:
				return KeyEvent.VK_MINUS;
			case 0xBE:
				return KeyEvent.VK_PERIOD;
			case 0xBF:
				return KeyEvent.VK_SLASH;
			case 0xDB:
				return KeyEvent.VK_OPEN_BRACKET;
			case 0xDC:
				return KeyEvent.VK_BACK_SLASH;
			case 0xDD:
				return KeyEvent.VK_CLOSE_BRACKET;
			default:
				return key;
		}
	}

	private static void mouse(int type, int x, int y, int current)
	{
		if (type == WM_MOUSEMOVE)
		{
			int id = buttons == 0 ? MouseEvent.MOUSE_MOVED : MouseEvent.MOUSE_DRAGGED;

			if (locked)
			{
				int dx = x - width / 2;
				int dy = y - height / 2;
				if (dx == 0 && dy == 0)
					return;

				WinWindow.center(window, width / 2, height / 2);
				WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(), dx, dy);
			}
			else
				WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers());

			return;
		}

		int button;

		if (type == WM_LBUTTONDOWN || type == WM_LBUTTONUP)
			button = MouseEvent.BUTTON1;
		else if (type == WM_MBUTTONDOWN || type == WM_MBUTTONUP)
			button = MouseEvent.BUTTON2;
		else if (type == WM_RBUTTONDOWN || type == WM_RBUTTONUP)
			button = MouseEvent.BUTTON3;
		else
			return;

		int mask = InputEvent.BUTTON1_DOWN_MASK << (button - 1);

		if (type == WM_LBUTTONDOWN || type == WM_MBUTTONDOWN || type == WM_RBUTTONDOWN)
		{
			if (buttons == 0)
				WinWindow.capture(window);

			buttons |= mask;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, button, modifiers());
		}
		else
		{
			boolean pressed = (buttons & mask) != 0;
			buttons &= ~mask;

			if (buttons == 0)
				WinWindow.capture(0);

			WindowSystem.dispatchMouse(MouseEvent.MOUSE_RELEASED, x, y, button, modifiers());

			if (pressed && generation == current && x >= 0 && y >= 0 && x < width && y < height)
				WindowSystem.dispatchMouse(MouseEvent.MOUSE_CLICKED, x, y, button, modifiers());
		}
	}

	private static void pump()
	{
		// A listener can close the window and open another with the same handle.
		int current = generation;

		// Bound each pass so a busy input queue cannot starve the frame callback.
		for (int i = 0; i < 256 && window != 0 && WinWindow.peek(message); i++)
		{
			int type = (int) message[1];

			if (type == WM_QUIT || message[0] == window && type == WM_CLOSE)
			{
				WindowSystem.dispatchClose();
				return;
			}

			if (message[0] == window)
			{
				int code = (int) message[2];
				int data = (int) message[3];

				if (type == WM_KEYDOWN || type == WM_SYSKEYDOWN)
					WindowSystem.dispatchKey(KeyEvent.KEY_PRESSED, keyCode(code), KeyEvent.CHAR_UNDEFINED, modifiers());
				else if (type == WM_KEYUP || type == WM_SYSKEYUP)
					WindowSystem.dispatchKey(KeyEvent.KEY_RELEASED, keyCode(code), KeyEvent.CHAR_UNDEFINED, modifiers());
				else if (type == WM_CHAR)
					WindowSystem.dispatchKey(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, code == 13 ? 10 : code, modifiers());
				else if (type >= WM_MOUSEMOVE && type <= WM_MBUTTONUP)
					mouse(type, (short) data, data >> 16, current);
				else if (type == WM_MOUSEWHEEL)
					WinWindow.wheel(window, (short) data, data >> 16, -(code >> 16), modifiers());
			}

			if (generation != current)
				return;

			WinWindow.dispatch(message);
		}

		// DefWindowProcW handles synchronous messages, including title-bar close and resize.
		if (window == 0)
			return;

		if (!WinWindow.isWindow(window))
		{
			WindowSystem.dispatchClose();
			return;
		}

		boolean active = WinWindow.focused(window);

		if (active != focused)
		{
			focused = active;

			if (!focused)
			{
				setPointerLock(false);

				if (buttons != 0)
				{
					buttons = 0;
					WinWindow.capture(0);
				}
			}

			WindowSystem.dispatchFocus(focused);
		}

		if (generation != current)
			return;

		WinWindow.clientSize(window, rect);

		if (width != rect[2] || height != rect[3])
		{
			width = rect[2];
			height = rect[3];
			WindowSystem.dispatchResize(width, height);
		}
	}

	static void run()
	{
		long next = System.nanoTime();

		try
		{
			while (WindowSystem.isOpen())
			{
				pump();

				if (!WindowSystem.isOpen())
					break;

				if (width == 0 || height == 0)
				{
					WinWindow.sleep(16);
					continue;
				}

				long now = System.nanoTime();

				if (now < next)
				{
					WinWindow.sleep((int) ((next - now) / 1000000L));
					continue;
				}

				WindowSystem.dispatchFrame();
				next += 16666667L;

				if (next < now)
					next = now + 16666667L;
			}
		}
		finally
		{
			WindowSystem.close();
		}
	}
}

package java.platform;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

/**
 * @author Konloch
 * @date 12/18/2026
 */
class WindowBackend
{
	private static final int KEY_PRESS = 2, KEY_RELEASE = 3, BUTTON_PRESS = 4, BUTTON_RELEASE = 5;
	private static final int MOTION = 6, ENTER = 7, LEAVE = 8, FOCUS_IN = 9, FOCUS_OUT = 10;
	private static final int DESTROY = 17, CONFIGURE = 22, CLIENT_MESSAGE = 33;
	private static int width, height, buttons;
	private static int[] event;
	private static boolean focused, locked;

	static void open(String title, int w, int h)
	{
		// XEvent occupies 24 native longs. Field offsets are in 32-bit words.
		if (event == null)
			event = new int[24 * MAGIC.ptrSize / 4];

		LinWindow.open(title, w, h);
		width = w;
		height = h;
	}

	static void close()
	{
		LinWindow.close();
		buttons = 0;
		focused = false;
		locked = false;
	}

	static void setTitle(String title)
	{
		LinWindow.setTitle(title);
	}

	static void resize(int w, int h)
	{
		LinWindow.resize(w, h);
	}

	static void present(int[] pixels, int offset, int w, int h)
	{
		LinWindow.present(pixels, offset, w, h, width, height);
	}

	static void setKeyboardVisible(boolean visible)
	{
		// The desktop manages its own keyboard.
	}

	static void setPointerLock(boolean lock)
	{
		if (locked == lock || lock && !focused)
			return;

		locked = LinWindow.grab(lock);

		if (locked)
			LinWindow.center(width / 2, height / 2);
	}

	private static int modifiers(int state)
	{
		int flags = buttons;

		if ((state & 1) != 0)
			flags |= InputEvent.SHIFT_DOWN_MASK;

		if ((state & 4) != 0)
			flags |= InputEvent.CTRL_DOWN_MASK;

		if ((state & 8) != 0)
			flags |= InputEvent.ALT_DOWN_MASK;

		if ((state & 64) != 0)
			flags |= InputEvent.META_DOWN_MASK;

		return flags;
	}

	private static int keyCode(int key)
	{
		if (key >= 'a' && key <= 'z')
			return key - 'a' + KeyEvent.VK_A;

		if (key >= 0xFFBE && key <= 0xFFC9)
			return key - 0xFFBE + KeyEvent.VK_F1;

		if (key >= 0xFFB0 && key <= 0xFFB9)
			return key - 0xFFB0 + KeyEvent.VK_NUMPAD0;

		switch (key)
		{
			case 0x27:
				return KeyEvent.VK_QUOTE;
			case 0x60:
				return KeyEvent.VK_BACK_QUOTE;
			case 0xFF08:
				return KeyEvent.VK_BACK_SPACE;
			case 0xFE20: // ISO_Left_Tab
			case 0xFF09:
				return KeyEvent.VK_TAB;
			case 0xFF0B:
				return KeyEvent.VK_CLEAR;
			case 0xFF0D:
				return KeyEvent.VK_ENTER;
			case 0xFF13:
				return KeyEvent.VK_PAUSE;
			case 0xFF14:
				return KeyEvent.VK_SCROLL_LOCK;
			case 0xFF1B:
				return KeyEvent.VK_ESCAPE;
			case 0xFF50:
				return KeyEvent.VK_HOME;
			case 0xFF51:
				return KeyEvent.VK_LEFT;
			case 0xFF52:
				return KeyEvent.VK_UP;
			case 0xFF53:
				return KeyEvent.VK_RIGHT;
			case 0xFF54:
				return KeyEvent.VK_DOWN;
			case 0xFF55:
				return KeyEvent.VK_PAGE_UP;
			case 0xFF56:
				return KeyEvent.VK_PAGE_DOWN;
			case 0xFF57:
				return KeyEvent.VK_END;
			case 0xFF61:
				return KeyEvent.VK_PRINTSCREEN;
			case 0xFF63:
				return KeyEvent.VK_INSERT;
			case 0xFF67:
				return KeyEvent.VK_CONTEXT_MENU;
			case 0xFF6A:
				return KeyEvent.VK_HELP;
			case 0xFF7F:
				return KeyEvent.VK_NUM_LOCK;
			case 0xFF8D:
				return KeyEvent.VK_ENTER;
			case 0xFFE1:
			case 0xFFE2:
				return KeyEvent.VK_SHIFT;
			case 0xFFE3:
			case 0xFFE4:
				return KeyEvent.VK_CONTROL;
			case 0xFFE5:
				return KeyEvent.VK_CAPS_LOCK;
			case 0xFFE7:
			case 0xFFE8:
				return KeyEvent.VK_META;
			case 0xFFE9:
			case 0xFFEA:
				return KeyEvent.VK_ALT;
			case 0xFFEB:
			case 0xFFEC:
				return KeyEvent.VK_WINDOWS;
			case 0xFFFF:
				return KeyEvent.VK_DELETE;
			default:
				return key >= 32 && key <= 126 ? key : KeyEvent.VK_UNDEFINED;
		}
	}

	private static void key(int type)
	{
		int code = keyCode(LinWindow.symbol(event));
		int flags = modifiers(event[LinWindow.STATE]);

		if (type == KEY_RELEASE)
		{
			WindowSystem.dispatchKey(KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, flags);
			return;
		}

		int character = LinWindow.character(event);
		WindowSystem.dispatchKey(KeyEvent.KEY_PRESSED, code, KeyEvent.CHAR_UNDEFINED, flags);

		if (character >= 0)
			WindowSystem.dispatchKey(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, character == 13 ? 10 : character, flags);
	}

	private static void mouse(int type)
	{
		int x = event[LinWindow.POSITION], y = event[LinWindow.POSITION + 1], state = event[LinWindow.STATE];

		if (type == ENTER || type == LEAVE)
		{
			int id = type == ENTER ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_EXITED;
			WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(event[LinWindow.CROSSING_STATE]));
			return;
		}

		if (type == MOTION)
		{
			int id = buttons == 0 ? MouseEvent.MOUSE_MOVED : MouseEvent.MOUSE_DRAGGED;

			if (locked)
			{
				int dx = x - width / 2;
				int dy = y - height / 2;
				if (dx == 0 && dy == 0)
					return;

				LinWindow.center(width / 2, height / 2);
				WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(state), dx, dy);
			}
			else
				WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(state));

			return;
		}

		int button = event[LinWindow.STATE + 1];
		if (type == BUTTON_PRESS && (button == 4 || button == 5))
		{
			WindowSystem.dispatchWheel(x, y, button == 4 ? -120 : 120, modifiers(state));
			return;
		}

		if (button < MouseEvent.BUTTON1 || button > MouseEvent.BUTTON3)
			return;

		int mask = InputEvent.BUTTON1_DOWN_MASK << (button - 1);

		if (type == BUTTON_PRESS)
		{
			buttons |= mask;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, button, modifiers(state));
		}
		else
		{
			boolean pressed = (buttons & mask) != 0;
			buttons &= ~mask;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_RELEASED, x, y, button, modifiers(state));

			if (pressed && x >= 0 && y >= 0 && x < width && y < height)
				WindowSystem.dispatchMouse(MouseEvent.MOUSE_CLICKED, x, y, button, modifiers(state));
		}
	}

	private static void pump()
	{
		for (int i = 0; i < 256 && WindowSystem.isOpen() && LinWindow.poll(event); i++)
		{
			int type = event[0];

			if (type == DESTROY || type == CLIENT_MESSAGE && LinWindow.closing(event))
			{
				WindowSystem.dispatchClose();
				return;
			}

			if (type == KEY_PRESS || type == KEY_RELEASE)
				key(type);
			else if (type >= BUTTON_PRESS && type <= LEAVE)
				mouse(type);
			else if (type == CONFIGURE)
			{
				int w = event[LinWindow.SIZE], h = event[LinWindow.SIZE + 1];
				if (w <= 0 || h <= 0 || width == w && height == h)
					continue;

				width = w;
				height = h;
				WindowSystem.dispatchResize(width, height);
			}
			else if (type == FOCUS_IN || type == FOCUS_OUT)
			{
				focused = type == FOCUS_IN;

				if (!focused)
				{
					setPointerLock(false);
					buttons = 0;
				}

				WindowSystem.dispatchFocus(focused);
			}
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

				long now = System.nanoTime();

				if (now < next)
				{
					LinWindow.sleep((int) ((next - now) / 1000L));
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

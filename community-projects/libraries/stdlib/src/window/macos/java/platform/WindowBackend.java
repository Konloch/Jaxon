package java.platform;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class WindowBackend
{
	private static final int LEFT_DOWN = 1, LEFT_UP = 2, RIGHT_DOWN = 3, RIGHT_UP = 4;
	private static final int MOVED = 5, LEFT_DRAGGED = 6, RIGHT_DRAGGED = 7;
	private static final int KEY_DOWN = 10, KEY_UP = 11, FLAGS_CHANGED = 12;
	private static final int SCROLL = 22, OTHER_DOWN = 25, OTHER_UP = 26, OTHER_DRAGGED = 27;
	static int width, height;
	private static int buttons, generation;
	private static long mode;
	private static double[] values;
	private static double wheel, motionX, motionY;
	private static boolean focused, locked, inside;

	static void open(String title, int w, int h)
	{
		if (values == null)
			values = new double[4];

		MacWindow.open(title, w, h);

		try
		{
			mode = MAGIC.rMem64(MacWindow.symbol("NSDefaultRunLoopMode"));
			MacWindow.send(MacWindow.window, "setAcceptsMouseMovedEvents:", 1);
			width = w;
			height = h;
			generation++;
		}
		catch (RuntimeException e)
		{
			MacWindow.close();
			throw e;
		}
	}

	static void close()
	{
		setPointerLock(false);
		MacWindow.close();
		buttons = 0;
		wheel = 0;
		focused = false;
		inside = false;
	}

	static void setTitle(String title)
	{
		MacWindow.setTitle(title);
	}

	static void resize(int w, int h)
	{
		MacWindow.resize(w, h);
	}

	static void present(int[] pixels, int offset, int w, int h)
	{
		MacWindow.present(pixels, offset, w, h);
	}

	static void setKeyboardVisible(boolean visible)
	{
		// The desktop manages its own keyboard.
	}

	static void setPointerLock(boolean lock)
	{
		if (locked == lock || lock && !focused)
			return;

		if (!MacWindow.associate(!lock))
			return;

		MacWindow.send(MacWindow.type("NSCursor"), lock ? "hide" : "unhide");
		locked = lock;
		motionX = motionY = 0;
	}

	private static int modifiers(int state)
	{
		int flags = buttons;

		if ((state & 0x20000) != 0)
			flags |= InputEvent.SHIFT_DOWN_MASK;

		if ((state & 0x40000) != 0)
			flags |= InputEvent.CTRL_DOWN_MASK;

		if ((state & 0x80000) != 0)
			flags |= InputEvent.ALT_DOWN_MASK;

		if ((state & 0x100000) != 0)
			flags |= InputEvent.META_DOWN_MASK;

		return flags;
	}

	// Cocoa BOOL results only occupy the low byte of the return register.
	private static boolean flag(long object, String selector)
	{
		return (byte) MacWindow.send(object, selector) != 0;
	}

	private static int keyCode(int key)
	{
		if (key >= 'a' && key <= 'z')
			return key - 'a' + KeyEvent.VK_A;

		if (key >= 0xF704 && key <= 0xF70F)
			return key - 0xF704 + KeyEvent.VK_F1;

		switch (key)
		{
			case 3:
			case 13:
				return KeyEvent.VK_ENTER;
			case 25:
				return KeyEvent.VK_TAB;
			case 0x27:
				return KeyEvent.VK_QUOTE;
			case 0x60:
				return KeyEvent.VK_BACK_QUOTE;
			case 127:
				return KeyEvent.VK_BACK_SPACE;
			case 0xF700:
				return KeyEvent.VK_UP;
			case 0xF701:
				return KeyEvent.VK_DOWN;
			case 0xF702:
				return KeyEvent.VK_LEFT;
			case 0xF703:
				return KeyEvent.VK_RIGHT;
			case 0xF727:
				return KeyEvent.VK_INSERT;
			case 0xF728:
				return KeyEvent.VK_DELETE;
			case 0xF729:
				return KeyEvent.VK_HOME;
			case 0xF72B:
				return KeyEvent.VK_END;
			case 0xF72C:
				return KeyEvent.VK_PAGE_UP;
			case 0xF72D:
				return KeyEvent.VK_PAGE_DOWN;
			default:
				return key >= 0 && key <= 126 ? key : KeyEvent.VK_UNDEFINED;
		}
	}

	private static void modifier(int key, int state)
	{
		int code, mask;

		switch (key)
		{
			case 54:
			case 55:
				code = KeyEvent.VK_META;
				mask = 0x100000;
				break;
			case 56:
			case 60:
				code = KeyEvent.VK_SHIFT;
				mask = 0x20000;
				break;
			case 57:
				code = KeyEvent.VK_CAPS_LOCK;
				mask = 0x10000;
				break;
			case 58:
			case 61:
				code = KeyEvent.VK_ALT;
				mask = 0x80000;
				break;
			case 59:
			case 62:
				code = KeyEvent.VK_CONTROL;
				mask = 0x40000;
				break;
			default:
				return;
		}

		int id = (state & mask) == 0 ? KeyEvent.KEY_RELEASED : KeyEvent.KEY_PRESSED;
		WindowSystem.dispatchKey(id, code, KeyEvent.CHAR_UNDEFINED, modifiers(state));
	}

	private static void key(long event, int type, int state)
	{
		if (type == FLAGS_CHANGED)
		{
			modifier((char) MacWindow.send(event, "keyCode"), state);
			return;
		}

		long text = MacWindow.send(event, "charactersIgnoringModifiers");
		int code = KeyEvent.VK_UNDEFINED;

		if (MacWindow.send(text, "length") > 0)
			code = keyCode((char) MacWindow.send(text, "characterAtIndex:", 0));

		int flags = modifiers(state);
		int id = type == KEY_DOWN ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED;
		int current = generation;

		if (WindowSystem.dispatchKey(id, code, KeyEvent.CHAR_UNDEFINED, flags) || type == KEY_UP || (flags & InputEvent.META_DOWN_MASK) != 0)
			return;

		text = MacWindow.send(event, "characters");
		int length = (int) MacWindow.send(text, "length");
		for (int i = 0; i < length && current == generation && WindowSystem.isOpen(); i++)
		{
			int c = (char) MacWindow.send(text, "characterAtIndex:", i);
			if (c >= 0xF700 && c <= 0xF8FF)
				continue;

			if (c == 13 || c == 3)
				c = 10;
			else if (c == 127)
				c = 8;

			WindowSystem.dispatchKey(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, c, flags);
		}
	}

	private static void mouse(long event, int type, int state)
	{
		MacWindow.result(event, "locationInWindow", MAGIC.addr(values[0]));
		int x = (int) values[0], y = height - 1 - (int) values[1];
		boolean over = values[0] >= 0 && values[1] >= 0 && x < width && y >= 0;
		int current = generation;

		if (inside != over && !locked)
		{
			inside = over;
			int id = inside ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_EXITED;
			WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(state));
		}

		if (!WindowSystem.isOpen() || current != generation || !over && buttons == 0 && !locked)
			return;

		if (type == SCROLL)
		{
			MacWindow.result(event, "scrollingDeltaY", MAGIC.addr(values[0]));
			// Precise devices report points. Map ten points to one wheel step.
			wheel -= values[0] * (flag(event, "hasPreciseScrollingDeltas") ? 12 : 120);
			int delta = (int) wheel;
			wheel -= delta;

			if (delta != 0)
				WindowSystem.dispatchWheel(x, y, delta, modifiers(state));

			return;
		}

		if (type == MOVED || type == LEFT_DRAGGED || type == RIGHT_DRAGGED || type == OTHER_DRAGGED)
		{
			int id = buttons == 0 ? MouseEvent.MOUSE_MOVED : MouseEvent.MOUSE_DRAGGED;

			if (locked)
			{
				MacWindow.result(event, "deltaX", MAGIC.addr(values[0]));
				MacWindow.result(event, "deltaY", MAGIC.addr(values[1]));
				motionX += values[0];
				motionY += values[1];
				int dx = (int) motionX, dy = (int) motionY;
				motionX -= dx;
				motionY -= dy;
				WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(state), dx, dy);
			}
			else
				WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, modifiers(state));

			return;
		}

		int button;

		if (type == LEFT_DOWN || type == LEFT_UP)
			button = MouseEvent.BUTTON1;
		else if (type == RIGHT_DOWN || type == RIGHT_UP)
			button = MouseEvent.BUTTON3;
		else if (MacWindow.send(event, "buttonNumber") == 2)
			button = MouseEvent.BUTTON2;
		else
			return;

		int mask = InputEvent.BUTTON1_DOWN_MASK << (button - 1);

		if (type == LEFT_DOWN || type == RIGHT_DOWN || type == OTHER_DOWN)
		{
			buttons |= mask;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, button, modifiers(state));
		}
		else
		{
			boolean pressed = (buttons & mask) != 0;
			buttons &= ~mask;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_RELEASED, x, y, button, modifiers(state));

			if (pressed && over && current == generation)
				WindowSystem.dispatchMouse(MouseEvent.MOUSE_CLICKED, x, y, button, modifiers(state));
		}
	}

	private static void pump()
	{
		int current = generation;
		for (int i = 0; i < 256 && WindowSystem.isOpen() && current == generation; i++)
		{
			long event = MacWindow.send(MacWindow.app, "nextEventMatchingMask:untilDate:inMode:dequeue:", -1L, 0, mode, 1);
			if (event == 0)
				break;

			int type = (int) MacWindow.send(event, "type");

			if (MacWindow.send(event, "window") == MacWindow.window)
			{
				int state = (int) MacWindow.send(event, "modifierFlags");

				if (type >= KEY_DOWN && type <= FLAGS_CHANGED)
				{
					key(event, type, state);
					continue;
				}

				if (type >= LEFT_DOWN && type <= RIGHT_DRAGGED || type == SCROLL || type >= OTHER_DOWN && type <= OTHER_DRAGGED)
					mouse(event, type, state);
			}

			if (WindowSystem.isOpen() && current == generation)
				MacWindow.send(MacWindow.app, "sendEvent:", event);
		}

		if (!WindowSystem.isOpen() || current != generation)
			return;

		MacWindow.send(MacWindow.app, "updateWindows");

		if (!flag(MacWindow.window, "isVisible") && !flag(MacWindow.window, "isMiniaturized") && !flag(MacWindow.app, "isHidden"))
		{
			WindowSystem.dispatchClose();
			return;
		}

		boolean active = flag(MacWindow.window, "isKeyWindow");

		if (focused != active)
		{
			focused = active;

			if (!focused)
			{
				setPointerLock(false);
				buttons = 0;
				wheel = 0;
			}

			WindowSystem.dispatchFocus(focused);
		}

		if (!WindowSystem.isOpen() || current != generation)
			return;

		MacWindow.result(MacWindow.view, "bounds", MAGIC.addr(values[0]));
		int w = (int) values[2], h = (int) values[3];

		if (w > 0 && h > 0 && (w != width || h != height))
		{
			width = w;
			height = h;
			WindowSystem.dispatchResize(w, h);
		}
	}

	static void run()
	{
		long next = System.nanoTime();

		try
		{
			while (WindowSystem.isOpen())
			{
				long pool = MacWindow.pool();

				try
				{
					pump();

					if (!WindowSystem.isOpen())
						break;

					long now = System.nanoTime();

					if (now < next)
					{
						MacWindow.sleep((int) ((next - now) / 1000L));
						continue;
					}

					WindowSystem.dispatchFrame();
					next += 16666667L;

					if (next < now)
						next = now + 16666667L;
				}
				finally
				{
					MacWindow.drain(pool);
				}
			}
		}
		finally
		{
			WindowSystem.close();
		}
	}
}

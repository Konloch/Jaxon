package java.platform;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.TouchEvent;
import kernel.android.Android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class WindowBackend
{
	private static final int USLEEP = 6, SET_GEOMETRY = 11, LOCK = 12, UNLOCK_AND_POST = 13;
	private static final int GET_EVENT = 14, PRE_DISPATCH = 15, FINISH_EVENT = 16, GET_TYPE = 17;
	private static final int MOTION_ACTION = 18, MOTION_X = 19, MOTION_Y = 20;
	private static final int KEY_ACTION = 21, KEY_CODE = 22, KEY_META_STATE = 23;
	private static final int POINTER_COUNT = 27, POINTER_ID = 28, SHOW_KEYBOARD = 29, HIDE_KEYBOARD = 30;
	private static final int GET_SOURCE = 31, TOUCHSCREEN = 0x1002;
	private static final int DOWN = 0, UP = 1, MOVE = 2, CANCEL = 3, POINTER_DOWN = 5, POINTER_UP = 6, HOVER_MOVE = 7;
	private static final int KEY = 1, MOTION = 2, RGBA_8888 = 1;
	private static long window;
	private static long[] buffer;
	private static int[] pointers, pointerX, pointerY;
	private static int count, index, primary, source;
	private static int left, top, viewWidth, viewHeight;
	static int width, height;
	private static int type, action, code, flags, meta, lastX, lastY;
	private static boolean focused, pressed, locked, keyboard;

	static void open(String title, int w, int h)
	{
		if (buffer == null)
		{
			buffer = new long[6];
			pointers = new int[32];
			pointerX = new int[32];
			pointerY = new int[32];
		}

		primary = -1;
		resize(w, h);
	}

	static void close()
	{
		setKeyboardVisible(false);

		window = 0;
		viewWidth = 0;
		viewHeight = 0;
		focused = false;
		pressed = false;
		locked = false;
	}

	static void setTitle(String title)
	{
		// NativeActivity uses the application label from the manifest.
	}

	static void resize(int w, int h)
	{
		width = w;
		height = h;
	}

	static void setPointerLock(boolean lock)
	{
		locked = lock;
	}

	static void setKeyboardVisible(boolean visible)
	{
		if (!visible && !keyboard)
			return;

		keyboard = visible;
		Android.lock();

		try
		{
			long state = Android.state();
			if (MAGIC.rMem64(state + 32) == 0)
				Android.call(Android.slot(visible ? SHOW_KEYBOARD : HIDE_KEYBOARD), MAGIC.rMem64(state), 0, 0, 0, 0, 0);
		}
		finally
		{
			Android.unlock();
		}
	}

	static void viewport(int columns, int rows)
	{
		// Keep the application coordinate system when the device rotates.
		viewWidth = columns;
		viewHeight = rows;

		if ((long) columns * height > (long) rows * width)
			viewWidth = (int) ((long) rows * width / height);
		else
			viewHeight = (int) ((long) columns * height / width);

		left = (columns - viewWidth) / 2;
		top = (rows - viewHeight) / 2;
	}

	private static void draw(int[] pixels, int offset, int w, int h)
	{
		long address = MAGIC.addr(buffer[0]);
		int columns = MAGIC.rMem32(address), rows = MAGIC.rMem32(address + 4);
		int stride = MAGIC.rMem32(address + 8);
		long dest = MAGIC.rMem64(address + 16);

		if (columns <= 0 || rows <= 0 || stride < columns || dest == 0 || MAGIC.rMem32(address + 12) != RGBA_8888)
			return;

		viewport(columns, rows);

		for (int row = 0; row < rows; row++)
		{
			int col = 0;
			if (row >= top && row < top + viewHeight)
			{
				for (; col < left; col++)
					MAGIC.wMem32(dest + col * 4, 0xFF000000);

				int start = offset + (int) ((long) (row - top) * h / viewHeight) * w;
				int index = start, fraction = 0;
				for (; col < left + viewWidth; col++)
				{
					MAGIC.wMem32(dest + col * 4, pixels[index] | 0xFF000000);
					fraction += w;

					while (fraction >= viewWidth)
					{
						index++;
						fraction -= viewWidth;
					}
				}
			}

			for (; col < columns; col++)
				MAGIC.wMem32(dest + col * 4, 0xFF000000);

			dest += stride * 4;
		}
	}

	static void present(int[] pixels, int offset, int w, int h)
	{
		Android.lock();

		try
		{
			long surface = MAGIC.rMem64(Android.state() + 8);
			if (surface == 0 || MAGIC.rMem64(Android.state() + 24) == 0)
				return;

			if (window != surface)
			{
				if ((int) Android.call(Android.slot(SET_GEOMETRY), surface, 0, 0, RGBA_8888, 0, 0) != 0)
					return;

				window = surface;
			}

			if ((int) Android.call(Android.slot(LOCK), surface, MAGIC.addr(buffer[0]), 0, 0, 0, 0) != 0)
				return;

			try
			{
				draw(pixels, offset, w, h);
			}
			finally
			{
				Android.call(Android.slot(UNLOCK_AND_POST), surface, 0, 0, 0, 0, 0);
			}
		}
		finally
		{
			Android.unlock();
		}
	}

	private static int keyCode(int key)
	{
		if (key >= 29 && key <= 54)
			return key - 29 + KeyEvent.VK_A;

		if (key >= 7 && key <= 16)
			return key - 7 + KeyEvent.VK_0;

		if (key >= 131 && key <= 142)
			return key - 131 + KeyEvent.VK_F1;

		switch (key)
		{
			case 19:
				return KeyEvent.VK_UP;
			case 20:
				return KeyEvent.VK_DOWN;
			case 21:
				return KeyEvent.VK_LEFT;
			case 22:
				return KeyEvent.VK_RIGHT;
			case 23:
			case 66:
				return KeyEvent.VK_ENTER;
			case 55:
				return KeyEvent.VK_COMMA;
			case 56:
				return KeyEvent.VK_PERIOD;
			case 57:
			case 58:
				return KeyEvent.VK_ALT;
			case 59:
			case 60:
				return KeyEvent.VK_SHIFT;
			case 61:
				return KeyEvent.VK_TAB;
			case 62:
				return KeyEvent.VK_SPACE;
			case 67:
				return KeyEvent.VK_BACK_SPACE;
			case 68:
				return KeyEvent.VK_BACK_QUOTE;
			case 69:
				return KeyEvent.VK_MINUS;
			case 70:
				return KeyEvent.VK_EQUALS;
			case 71:
				return KeyEvent.VK_OPEN_BRACKET;
			case 72:
				return KeyEvent.VK_CLOSE_BRACKET;
			case 73:
				return KeyEvent.VK_BACK_SLASH;
			case 74:
				return KeyEvent.VK_SEMICOLON;
			case 75:
				return KeyEvent.VK_QUOTE;
			case 76:
				return KeyEvent.VK_SLASH;
			case 92:
				return KeyEvent.VK_PAGE_UP;
			case 93:
				return KeyEvent.VK_PAGE_DOWN;
			case 111:
				return KeyEvent.VK_ESCAPE;
			case 112:
				return KeyEvent.VK_DELETE;
			case 113:
			case 114:
				return KeyEvent.VK_CONTROL;
			case 122:
				return KeyEvent.VK_HOME;
			case 123:
				return KeyEvent.VK_END;
			default:
				return KeyEvent.VK_UNDEFINED;
		}
	}

	private static int modifiers(int state)
	{
		int mask = 0;

		if ((state & 1) != 0)
			mask |= InputEvent.SHIFT_DOWN_MASK;

		if ((state & 2) != 0)
			mask |= InputEvent.ALT_DOWN_MASK;

		if ((state & 4096) != 0)
			mask |= InputEvent.CTRL_DOWN_MASK;

		if ((state & 65536) != 0)
			mask |= InputEvent.META_DOWN_MASK;

		return mask;
	}

	private static int read(int slot, long event)
	{
		return (int) Android.call(Android.slot(slot), event, 0, 0, 0, 0, 0);
	}

	private static int coordinate(int slot, long event, int pointer, int origin, int size, int view)
	{
		float position = Android.coordinate(Android.slot(slot), event, pointer) - origin;
		int value = (int) (position * size / view);
		return position < 0 && value == 0 ? -1 : value;
	}

	private static void readMotion(long event)
	{
		int value = read(MOTION_ACTION, event);
		action = value & 255;
		index = value >> 8 & 255;
		source = read(GET_SOURCE, event);
		count = read(POINTER_COUNT, event);

		if (action == CANCEL)
		{
			type = MOTION;
			return;
		}

		if (count <= index || count > pointers.length || viewWidth <= 0 || viewHeight <= 0)
			return;

		for (int i = 0; i < count; i++)
		{
			pointers[i] = (int) Android.call(Android.slot(POINTER_ID), event, i, 0, 0, 0, 0);
			pointerX[i] = coordinate(MOTION_X, event, i, left, width, viewWidth);
			pointerY[i] = coordinate(MOTION_Y, event, i, top, height, viewHeight);
		}

		type = MOTION;
	}

	private static boolean poll()
	{
		Android.lock();

		try
		{
			long queue = MAGIC.rMem64(Android.state() + 16);
			long event = 0;
			if (queue == 0 || (int) Android.call(Android.slot(GET_EVENT), queue, MAGIC.addr(event), 0, 0, 0, 0) < 0)
				return false;

			type = 0;

			if ((int) Android.call(Android.slot(PRE_DISPATCH), queue, event, 0, 0, 0, 0) != 0)
				return true;

			// Finish the event before invoking listeners that can close or repaint the window.
			int kind = read(GET_TYPE, event);

			if (kind == MOTION && focused)
				readMotion(event);
			else if (kind == KEY)
			{
				action = read(KEY_ACTION, event);
				code = keyCode(read(KEY_CODE, event));
				meta = read(KEY_META_STATE, event);
				flags = modifiers(meta);

				if (code != KeyEvent.VK_UNDEFINED && (action == DOWN || action == UP))
					type = KEY;
			}

			Android.call(Android.slot(FINISH_EVENT), queue, event, type == 0 ? 0 : 1, 0, 0, 0);
			return true;
		}
		finally
		{
			Android.unlock();
		}
	}

	private static void key()
	{
		if (action == UP)
		{
			WindowSystem.dispatchKey(KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, flags);
			return;
		}

		WindowSystem.dispatchKey(KeyEvent.KEY_PRESSED, code, KeyEvent.CHAR_UNDEFINED, flags);

		if ((flags & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK)) != 0)
			return;

		boolean shift = (flags & InputEvent.SHIFT_DOWN_MASK) != 0;
		int character = code;

		if (code >= KeyEvent.VK_A && code <= KeyEvent.VK_Z)
		{
			if (shift == ((meta & 0x100000) != 0))
				character += 'a' - 'A';
		}
		else if (code >= KeyEvent.VK_COMMA && code <= KeyEvent.VK_9)
		{
			if (shift)
			{
				String shifted = "<_>?)!@#$%^&*(";
				character = shifted.charAt(code - KeyEvent.VK_COMMA);
			}
		}
		else if (code == KeyEvent.VK_SEMICOLON)
			character = shift ? ':' : ';';
		else if (code == KeyEvent.VK_EQUALS)
			character = shift ? '+' : '=';
		else if (code == KeyEvent.VK_OPEN_BRACKET)
			character = shift ? '{' : '[';
		else if (code == KeyEvent.VK_CLOSE_BRACKET)
			character = shift ? '}' : ']';
		else if (code == KeyEvent.VK_BACK_SLASH)
			character = shift ? '|' : '\\';
		else if (code == KeyEvent.VK_BACK_QUOTE)
			character = shift ? '~' : '`';
		else if (code == KeyEvent.VK_QUOTE)
			character = shift ? '"' : '\'';
		else if (code != KeyEvent.VK_ENTER && code != KeyEvent.VK_SPACE && code != KeyEvent.VK_TAB && code != KeyEvent.VK_BACK_SPACE)
			return;

		WindowSystem.dispatchKey(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, character, flags);
	}

	private static void motion()
	{
		if (action == CANCEL)
		{
			primary = -1;
			WindowSystem.cancelTouches();
			mouse(CANCEL, lastX, lastY);
			return;
		}

		if ((source & TOUCHSCREEN) != TOUCHSCREEN || action == HOVER_MOVE)
		{
			mouse(action, pointerX[0], pointerY[0]);
			return;
		}

		if (action == MOVE)
		{
			for (int i = 0; i < count && WindowSystem.isOpen(); i++)
			{
				WindowSystem.dispatchTouch(TouchEvent.TOUCH_MOVED, pointers[i], pointerX[i], pointerY[i]);

				if (pointers[i] == primary)
					mouse(MOVE, pointerX[i], pointerY[i]);
			}

			return;
		}

		int pointer = pointers[index], x = pointerX[index], y = pointerY[index];

		if (action == DOWN || action == POINTER_DOWN)
		{
			if (x < 0 || y < 0 || x >= width || y >= height)
				return;

			WindowSystem.dispatchTouch(TouchEvent.TOUCH_PRESSED, pointer, x, y);

			if (action == DOWN)
			{
				primary = pointer;
				mouse(DOWN, x, y);
			}
		}
		else if (action == UP || action == POINTER_UP)
		{
			WindowSystem.dispatchTouch(TouchEvent.TOUCH_RELEASED, pointer, x, y);

			if (pointer == primary)
			{
				primary = -1;
				mouse(UP, x, y);
			}
		}
	}

	private static void mouse(int action, int x, int y)
	{
		boolean inside = x >= 0 && y >= 0 && x < width && y < height;

		if (action == DOWN && inside)
		{
			pressed = true;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
		}
		else if ((action == UP || action == CANCEL) && pressed)
		{
			pressed = false;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON1, 0);

			if (action == UP && inside)
				WindowSystem.dispatchMouse(MouseEvent.MOUSE_CLICKED, x, y, MouseEvent.BUTTON1, 0);
		}
		else if (action == MOVE || action == HOVER_MOVE)
		{
			int id = pressed ? MouseEvent.MOUSE_DRAGGED : MouseEvent.MOUSE_MOVED;
			int mask = pressed ? InputEvent.BUTTON1_DOWN_MASK : 0;
			WindowSystem.dispatchMouse(id, x, y, MouseEvent.NOBUTTON, mask, locked ? x - lastX : 0, locked ? y - lastY : 0);
		}

		lastX = x;
		lastY = y;
	}

	static void run()
	{
		long next = System.nanoTime();

		try
		{
			while (WindowSystem.isOpen())
			{
				boolean destroyed, active;
				Android.lock();

				try
				{
					long state = Android.state();
					destroyed = MAGIC.rMem64(state + 32) != 0;
					active = MAGIC.rMem64(state + 24) != 0 && MAGIC.rMem64(state + 8) != 0;
				}
				finally
				{
					Android.unlock();
				}

				if (destroyed)
				{
					WindowSystem.dispatchClose();
					break;
				}

				if (active != focused)
				{
					focused = active;

					if (!focused)
					{
						window = 0;
						primary = -1;
						mouse(CANCEL, lastX, lastY);
					}

					WindowSystem.dispatchFocus(focused);
				}

				for (int i = 0; i < 256 && WindowSystem.isOpen() && poll(); i++)
				{
					if (type == KEY)
						key();
					else if (type == MOTION)
						motion();
				}

				if (!WindowSystem.isOpen())
					break;

				long now = System.nanoTime();

				if (!active || now < next)
				{
					Android.call(Android.slot(USLEEP), active ? (next - now) / 1000L : 16667L, 0, 0, 0, 0, 0);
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

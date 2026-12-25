package java.platform;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.TouchEvent;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class WindowBackend
{
	private static final int ASPECT_FIT = 1;
	private static long imageView, link, primary;
	static long view;
	private static long frame, began, moved, ended, cancelled, responder, hasText, insert, delete;
	private static int lastX, lastY;
	static int width, height;
	private static boolean locked, keyboard, focused;
	private static double[] bounds, point;

	private static void register()
	{
		long cls = IOS.subclass("UIImageView", "JaxonImageView");
		IOS.protocol(cls, "UIKeyInput");
		frame = IOS.method(cls, "jaxonFrame:", "v@:@");
		began = IOS.method(cls, "touchesBegan:withEvent:", "v@:@@");
		moved = IOS.method(cls, "touchesMoved:withEvent:", "v@:@@");
		ended = IOS.method(cls, "touchesEnded:withEvent:", "v@:@@");
		cancelled = IOS.method(cls, "touchesCancelled:withEvent:", "v@:@@");
		responder = IOS.method(cls, "canBecomeFirstResponder", "B@:");
		hasText = IOS.method(cls, "hasText", "B@:");
		insert = IOS.method(cls, "insertText:", "v@:@");
		delete = IOS.method(cls, "deleteBackward", "v@:");
		IOS.register(cls);

		imageView = cls;
		bounds = new double[4];
		point = new double[2];
	}

	static void open(String title, int w, int h)
	{
		if (imageView == 0)
			register();

		long next = IOS.send(imageView, "new");

		try
		{
			if (next == 0)
				throw new RuntimeException("Could not create iOS image view");

			IOS.send(next, "setContentMode:", ASPECT_FIT);
			IOS.send(next, "setUserInteractionEnabled:", 1);
			IOS.send(next, "setMultipleTouchEnabled:", 1);
			IOS.send(next, "setBackgroundColor:", IOS.send(IOS.type("UIColor"), "blackColor"));
			setTitle(title);
			resize(w, h);
			IOS.send(IOS.controller, "setView:", next);
			view = next;
		}
		finally
		{
			IOS.send(next, "release");
		}
	}

	static void close()
	{
		if (link != 0)
		{
			IOS.send(link, "invalidate");
			link = 0;
		}

		setKeyboardVisible(false);
		IOS.send(IOS.controller, "setView:", 0);
		IosSurface.close();
		view = primary = 0;
		locked = false;
	}

	static void setTitle(String title)
	{
		IOS.send(IOS.controller, "setTitle:", IOS.string(title));
	}

	static void resize(int w, int h)
	{
		width = w;
		height = h;
	}

	static void present(int[] pixels, int offset, int w, int h)
	{
		IosSurface.present(view, pixels, offset, w, h, width, height);
	}

	static void setPointerLock(boolean lock)
	{
		locked = lock;
	}

	static void setKeyboardVisible(boolean visible)
	{
		keyboard = visible;

		if (visible && focused)
			IOS.send(view, "becomeFirstResponder");
		else if (!visible)
			IOS.send(view, "resignFirstResponder");
	}

	static void focus(boolean active)
	{
		focused = active;

		if (view == 0)
			return;

		if (link != 0)
			IOS.send(link, "setPaused:", active ? 0 : 1);

		if (!active && primary != 0)
		{
			primary = 0;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_RELEASED, lastX, lastY, MouseEvent.BUTTON1, 0);
		}

		WindowSystem.dispatchFocus(active);

		if (active && keyboard)
			setKeyboardVisible(true);
	}

	static void run()
	{
		if (link != 0)
			return;

		long modes = NativeLibrary.resolve("/System/Library/Frameworks/Foundation.framework/Foundation", "NSRunLoopCommonModes");
		long loop = IOS.send(IOS.type("NSRunLoop"), "mainRunLoop");
		link = IOS.send(IOS.type("CADisplayLink"), "displayLinkWithTarget:selector:", view, frame);

		if (link == 0)
			throw new RuntimeException("Could not schedule iOS frames");

		// Return to UIApplicationMain so UIKit can deliver input and display callbacks.
		IOS.send(link, "addToRunLoop:forMode:", loop, MAGIC.rMem64(modes));

		if (focused)
			focus(true);
	}

	private static void key(int character)
	{
		int code = character;

		if (character >= 'a' && character <= 'z')
			code = character - 'a' + KeyEvent.VK_A;
		else if (character > 126)
			code = KeyEvent.VK_UNDEFINED;

		WindowSystem.dispatchKey(KeyEvent.KEY_PRESSED, code, KeyEvent.CHAR_UNDEFINED, 0);
		WindowSystem.dispatchKey(KeyEvent.KEY_TYPED, KeyEvent.VK_UNDEFINED, character, 0);
		WindowSystem.dispatchKey(KeyEvent.KEY_RELEASED, code, KeyEvent.CHAR_UNDEFINED, 0);
	}

	// NSInvocation collects CGRect and CGPoint results from the floating-point registers.
	static void result(long object, String name, long argument, long address)
	{
		invoke(object, name, argument == 0 ? 0 : MAGIC.addr(argument), address);
	}

	static void invoke(long object, String name, long argument, long address)
	{
		long selector = IOS.selector(name);
		long signature = IOS.send(object, "methodSignatureForSelector:", selector);
		long call = IOS.send(IOS.type("NSInvocation"), "invocationWithMethodSignature:", signature);
		IOS.send(call, "setTarget:", object);
		IOS.send(call, "setSelector:", selector);

		if (argument != 0)
			IOS.send(call, "setArgument:atIndex:", argument, 2);

		IOS.send(call, "invoke");

		if (address != 0)
			IOS.send(call, "getReturnValue:", address);
	}

	private static void touch(long pointer, int id, int x, int y)
	{
		boolean inside = x >= 0 && y >= 0 && x < width && y < height;

		if (id == TouchEvent.TOUCH_PRESSED && !inside)
			return;

		long target = view;
		WindowSystem.dispatchTouch(id, (int) (pointer & 0x7FFFFFFF), x, y);

		if (view != target)
			return;

		// Mirror the primary touch for existing mouse listeners.
		if (id == TouchEvent.TOUCH_PRESSED && primary == 0)
		{
			primary = pointer;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK);
		}
		else if (pointer != primary)
			return;
		else if (id == TouchEvent.TOUCH_MOVED)
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_DRAGGED, x, y, MouseEvent.NOBUTTON, InputEvent.BUTTON1_DOWN_MASK,
					locked ? x - lastX : 0, locked ? y - lastY : 0);
		else
		{
			primary = 0;
			WindowSystem.dispatchMouse(MouseEvent.MOUSE_RELEASED, x, y, MouseEvent.BUTTON1, 0);

			if (view == target && id == TouchEvent.TOUCH_RELEASED && inside)
				WindowSystem.dispatchMouse(MouseEvent.MOUSE_CLICKED, x, y, MouseEvent.BUTTON1, 0);
		}

		lastX = x;
		lastY = y;
	}

	private static void touches(long set, int id)
	{
		result(view, "bounds", 0, MAGIC.addr(bounds[0]));

		if (bounds[2] <= 0 || bounds[3] <= 0)
			return;

		// Invert UIImageView's aspect fit transform after any device rotation.
		double scale = bounds[2] / width;
		if (scale * height > bounds[3])
			scale = bounds[3] / height;

		double left = bounds[0] + (bounds[2] - width * scale) / 2;
		double top = bounds[1] + (bounds[3] - height * scale) / 2;

		long target = view;
		long pointers = IOS.send(set, "objectEnumerator");
		while (view == target)
		{
			long pointer = IOS.send(pointers, "nextObject");
			if (pointer == 0)
				break;

			result(pointer, "locationInView:", view, MAGIC.addr(point[0]));
			int x = point[0] < left ? -1 : (int) ((point[0] - left) / scale);
			int y = point[1] < top ? -1 : (int) ((point[1] - top) / scale);
			touch(pointer, id, x, y);
		}
	}

	static long invoke(long self, long selector, long arg, long event)
	{
		if (self != view)
			return 0;

		if (selector == frame)
		{
			if (arg == link && focused)
				WindowSystem.dispatchFrame();

			return 0;
		}

		if (selector == responder || selector == hasText)
			return 1;

		if (selector == insert)
		{
			int length = (int) IOS.send(arg, "length");
			for (int i = 0; i < length && self == view; i++)
				key((char) IOS.send(arg, "characterAtIndex:", i));
		}
		else if (selector == delete)
			key(KeyEvent.VK_BACK_SPACE);
		else if (selector == began)
			touches(arg, TouchEvent.TOUCH_PRESSED);
		else if (selector == moved)
			touches(arg, TouchEvent.TOUCH_MOVED);
		else if (selector == ended)
			touches(arg, TouchEvent.TOUCH_RELEASED);
		else if (selector == cancelled)
			touches(arg, TouchEvent.TOUCH_CANCELLED);

		return 0;
	}
}

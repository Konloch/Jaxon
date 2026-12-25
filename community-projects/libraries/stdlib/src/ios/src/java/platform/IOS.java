package java.platform;

import java.io.IOException;
import kernel.Kernel;
import kernel.macos.Darwin;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public final class IOS extends NativeCallback
{
	private static byte[] buffer;
	private static long connect, activate, deactivate, disconnect, scene, window;
	static long controller;

	private IOS()
	{
	}

	private static long ascii(String text)
	{
		int length = text.length();

		if (buffer == null || buffer.length <= length)
			buffer = new byte[length < 128 ? 128 : length + 1];

		for (int i = 0; i < length; i++)
			buffer[i] = (byte) text.charAt(i);

		buffer[length] = 0;
		return MAGIC.addr(buffer[0]);
	}

	static long type(String name)
	{
		long cls = objc_getClass(ascii(name));

		if (cls == 0)
			throw new RuntimeException("Missing UIKit class " + name);

		return cls;
	}

	static long selector(String name)
	{
		return sel_registerName(ascii(name));
	}

	static long send(long object, String name)
	{
		return send(object, name, 0, 0);
	}

	static long send(long object, String name, long value)
	{
		return send(object, name, value, 0);
	}

	static long send(long object, String name, long a, long b)
	{
		return send(object, name, a, b, 0);
	}

	static long send(long object, String name, long a, long b, long c)
	{
		return objc_msgSend(object, selector(name), a, b, c);
	}

	static long string(String value)
	{
		byte[] text = (value + (char) 0).toByteArray();
		return send(type("NSString"), "stringWithUTF8String:", MAGIC.addr(text[0]));
	}

	static long subclass(String parent, String name)
	{
		long base = type(parent);
		long cls = objc_allocateClassPair(base, ascii(name), 0);

		if (cls == 0)
			throw new RuntimeException("Cannot create " + name);

		return cls;
	}

	static void protocol(long cls, String name)
	{
		if (!class_addProtocol(cls, objc_getProtocol(ascii(name))))
			throw new RuntimeException("Cannot adopt " + name);
	}

	static long method(long cls, String name, String encoding)
	{
		long id = selector(name);

		if (!class_addMethod(cls, id, NativeCallback.address(), ascii(encoding)))
			throw new RuntimeException("Cannot register " + name);

		return id;
	}

	static void register(long cls)
	{
		objc_registerClassPair(cls);
	}

	public static void launch() throws IOException
	{
		NativeLibrary kit = NativeLibrary.load("/System/Library/Frameworks/UIKit.framework/UIKit");

		try
		{
			long pool = send(type("NSAutoreleasePool"), "new");

			try
			{
				long app = subclass("NSObject", "JaxonAppDelegate");
				protocol(app, "UIApplicationDelegate");
				register(app);

				long delegate = subclass("NSObject", "JaxonSceneDelegate");
				protocol(delegate, "UIWindowSceneDelegate");
				connect = method(delegate, "scene:willConnectToSession:options:", "v@:@@@");
				activate = method(delegate, "sceneDidBecomeActive:", "v@:@");
				deactivate = method(delegate, "sceneWillResignActive:", "v@:@");
				disconnect = method(delegate, "sceneDidDisconnect:", "v@:@");
				register(delegate);

				NativeFunction main = kit.function("UIApplicationMain");
				main.call(new IOS(), Darwin.slot(0), Darwin.slot(1), 0, string("JaxonAppDelegate"), 0, 0);
			}
			finally
			{
				send(pool, "drain");
			}
		}
		finally
		{
			kit.close();
		}
	}

	private static void detach()
	{
		WindowBackend.focus(false);
		send(window, "setRootViewController:", 0);
		send(window, "release");
		window = scene = 0;
	}

	@Override
	public long invoke(long self, long selector, long arg, long data)
	{
		if (selector == connect)
		{
			if (window != 0)
				detach();

			// UIKit may reconnect the scene after the application has already started.
			boolean start = controller == 0;
			if (start)
				controller = send(type("UIViewController"), "new");

			scene = arg;
			window = send(send(type("UIWindow"), "alloc"), "initWithWindowScene:", scene);
			send(window, "setRootViewController:", controller);

			if (start)
				Kernel.start();

			send(window, "makeKeyAndVisible");
		}
		else if (selector == activate || selector == deactivate)
		{
			if (arg == scene)
				WindowBackend.focus(selector == activate);
		}
		else if (selector == disconnect)
		{
			if (arg == scene)
				detach();
		}
		else
			return WindowBackend.invoke(self, selector, arg, data);

		return 0;
	}

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long objc_getClass(long name);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long objc_getProtocol(long name);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long sel_registerName(long name);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long objc_msgSend(long object, long selector, long a, long b, long c);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native long objc_allocateClassPair(long parent, long name, long extra);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native boolean class_addProtocol(long cls, long protocol);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native boolean class_addMethod(long cls, long selector, long method, long types);

	@Import("/usr/lib/libobjc.A.dylib")
	private static native void objc_registerClassPair(long cls);
}

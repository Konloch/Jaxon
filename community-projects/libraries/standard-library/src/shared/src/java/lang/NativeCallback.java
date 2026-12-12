package java.lang;

import java.io.IOException;
import java.platform.Platform;

/**
 * Synchronous C callbacks run on the thread making the native call.
 *
 * @author Konloch
 * @since 12/11/2026
 */
public abstract class NativeCallback
{
	static NativeCallback current;
	Throwable failure;

	public abstract long invoke(long a, long b, long c, long d) throws IOException;

	public static long address()
	{
		return Platform.libraries().callback();
	}

	public static long dispatch(long a, long b, long c, long d)
	{
		NativeCallback callback = current;
		if (callback == null || callback.failure != null)
			return 0;

		// Never unwind a Java exception through a native stack frame.
		try
		{
			return callback.invoke(a, b, c, d);
		}
		catch (Throwable e)
		{
			callback.failure = e;
			return 0;
		}
	}
}

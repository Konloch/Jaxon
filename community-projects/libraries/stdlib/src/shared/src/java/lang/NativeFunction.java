package java.lang;

import java.io.IOException;

/**
 * Calls a C function using machine word arguments and a machine word result.
 *
 * @author Konloch
 * @since 12/11/2026
 */
public final class NativeFunction
{
	private final NativeLibrary library;
	private final long address;

	NativeFunction(NativeLibrary library, long address)
	{
		this.library = library;
		this.address = address;
	}

	public long call() throws IOException
	{
		return call(0, 0, 0, 0, 0, 0);
	}

	public long call(long a) throws IOException
	{
		return call(a, 0, 0, 0, 0, 0);
	}

	public long call(long a, long b) throws IOException
	{
		return call(a, b, 0, 0, 0, 0);
	}

	public long call(long a, long b, long c) throws IOException
	{
		return call(a, b, c, 0, 0, 0);
	}

	public long call(long a, long b, long c, long d) throws IOException
	{
		return call(a, b, c, d, 0, 0);
	}

	public long call(long a, long b, long c, long d, long e) throws IOException
	{
		return call(a, b, c, d, e, 0);
	}

	public long call(long a, long b, long c, long d, long e, long f) throws IOException
	{
		return library.call(address, a, b, c, d, e, f);
	}

	public long call(NativeCallback callback, long a, long b, long c, long d, long e, long f) throws IOException
	{
		if (callback == null)
			throw new NullPointerException("Callback is null");

		NativeCallback previous = NativeCallback.current;
		NativeCallback.current = callback;
		try
		{
			long result = call(a, b, c, d, e, f);
			if (callback.failure != null)
				throw new IOException("Native callback failed: " + callback.failure.getMessage());

			return result;
		}
		finally
		{
			callback.failure = null;
			NativeCallback.current = previous;
		}
	}
}

package kernel.macos;

import java.io.IOException;
import java.platform.NativeLibraries;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class MacLibraries implements NativeLibraries
{
	private static final int RTLD_NOW = 2, RTLD_LOCAL = 4;

	private static byte[] bytes(String name) throws IOException
	{
		if (name == null || name.length() == 0 || name.indexOf((char) 0) >= 0)
			throw new IOException("Invalid native name");

		return (name + (char) 0).toByteArray();
	}

	@Override
	public long load(String name) throws IOException
	{
		byte[] path = bytes(name);
		long handle = Darwin.call(Darwin.DLOPEN, MAGIC.addr(path[0]), RTLD_NOW | RTLD_LOCAL, 0);
		if (handle == 0)
			throw new IOException("Could not load library " + name);

		return handle;
	}

	@Override
	public long function(long handle, String name) throws IOException
	{
		byte[] symbol = bytes(name);
		long address = Darwin.call(Darwin.DLSYM, handle, MAGIC.addr(symbol[0]), 0);
		if (address == 0)
			throw new IOException("Could not find function " + name);

		return address;
	}

	@Override
	public void close(long handle) throws IOException
	{
		if (handle == 0)
			return;

		if ((int) Darwin.call(Darwin.DLCLOSE, handle, 0, 0) != 0)
			throw new IOException("Could not close library");
	}

	@Override
	public long call(long address, long a, long b, long c, long d, long e, long f)
	{
		if (address == 0)
			throw new IllegalArgumentException("Missing native function");

		return Native.call(address, a, b, c, d, e, f);
	}

	@Override
	public long callback()
	{
		return NativeBridge.callback();
	}
}

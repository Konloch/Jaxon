package kernel.linux;

import java.io.IOException;
import java.platform.NativeLibraries;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class LinLibraries implements NativeLibraries
{
	private static final int DLOPEN = 3, DLSYM = 2, RTLD_NOW = 2;
	private long dlclose;

	private static byte[] bytes(String name) throws IOException
	{
		if (name == null || name.length() == 0 || name.indexOf((char) 0) >= 0)
			throw new IOException("Invalid native name");

		return (name + (char) 0).toByteArray();
	}

	@Override
	public long load(String name) throws IOException
	{
		long dlopen = Native.slot(DLOPEN);

		//The static i386 startup code overlaps the dlopen slot.
		if (dlopen == 0 || Native.slot(DLSYM) == 0)
			throw new IOException("Linux executable has no dynamic loader");

		byte[] path = bytes(name);
		long handle = call(dlopen, MAGIC.addr(path[0]), RTLD_NOW, 0, 0, 0, 0);
		if (handle == 0)
			throw new IOException("Could not load library " + name);

		return handle;
	}

	@Override
	public long function(long handle, String name) throws IOException
	{
		long dlsym = Native.slot(DLSYM);
		if (dlsym == 0)
			throw new IOException("Linux executable has no dynamic loader");

		byte[] symbol = bytes(name);
		long address = call(dlsym, handle, MAGIC.addr(symbol[0]), 0, 0, 0, 0);
		if (address == 0)
			throw new IOException("Could not find function " + name);

		return address;
	}

	@Override
	public void close(long handle) throws IOException
	{
		if (handle == 0)
			return;

		if (dlclose == 0)
			dlclose = function(0, "dlclose");

		if ((int) call(dlclose, handle, 0, 0, 0, 0, 0) != 0)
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
		return MAGIC.ptrSize == 4 ? rte.X86Callback.cdecl() : rte.X86Callback.systemV();
	}
}

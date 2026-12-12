package kernel.windows;

import java.io.*;
import java.platform.NativeLibraries;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class WinLibraries implements NativeLibraries
{
	private static final int LOAD_LIBRARY_SEARCH_DLL_LOAD_DIR = 0x100, LOAD_LIBRARY_SEARCH_SYSTEM32 = 0x800;

	public long load(String name) throws IOException
	{
		int flags = LOAD_LIBRARY_SEARCH_SYSTEM32;

		if (name.indexOf('\\') >= 0 || name.indexOf('/') >= 0 || name.indexOf(':') >= 0)
		{
			File file = new File(name);
			if (!file.isAbsolute())
				throw new IOException("Expected an absolute DLL path: " + name);

			name = file.getPath();
			flags |= LOAD_LIBRARY_SEARCH_DLL_LOAD_DIR;
		}

		char[] path = WinServices.wide(name);
		long handle = WinBindings.loadLibraryExW(MAGIC.addr(path[0]), flags);
		if (handle == 0)
			throw new IOException("Could not load library " + name);

		return handle;
	}

	public long function(long handle, String name) throws IOException
	{
		byte[] symbol = new byte[name.length() + 1];
		for (int i = 0; i < name.length(); i++)
		{
			char c = name.charAt(i);
			if (c > 127)
				throw new IOException("Invalid DLL export name: " + name);

			symbol[i] = (byte) c;
		}

		long address = WinBindings.getProcAddress(handle, MAGIC.addr(symbol[0]));
		if (address == 0)
			throw new IOException("Could not find function " + name);

		return address;
	}

	public void close(long handle) throws IOException
	{
		if (WinBindings.freeLibrary(handle) == 0)
			throw new IOException("Could not release library");
	}

	public long call(long address, long a, long b, long c, long d, long e, long f)
	{
		return WinNative.call(address, a, b, c, d, e, f);
	}

	public long callback()
	{
		return MAGIC.ptrSize == 4 ? rte.X86Callback.cdecl() : rte.X86Callback.windows();
	}
}

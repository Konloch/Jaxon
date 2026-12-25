package java.lang;

import java.io.*;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public final class NativeLibrary implements Closeable
{
	private static NativeLibrary imports;
	private NativeLibrary next;
	private String name;
	private final NativeLibraries libraries;
	private long handle;
	private int calls;

	private NativeLibrary(NativeLibraries libraries, long handle)
	{
		this.libraries = libraries;
		this.handle = handle;
	}

	// Imported methods cache their addresses, so their libraries must stay loaded.
	public static long resolve(String name, String symbol)
	{
		try
		{
			NativeLibrary library = imports;
			while (library != null && !library.name.equals(name))
				library = library.next;

			if (library == null)
			{
				library = load(name);
				library.name = name;
				library.next = imports;
				imports = library;
			}

			return library.address(symbol);
		}
		catch (IOException e)
		{
			throw new RuntimeException("Could not import " + symbol + " from " + name, e);
		}
	}

	public static NativeLibrary load(String name) throws IOException
	{
		checkName(name);

		if (name.startsWith("./native/"))
		{
			String file = name.substring(9);
			if (file.length() == 0 || file.equals(".") || file.equals("..") || file.indexOf('/') >= 0 ||
					file.indexOf('\\') >= 0 || file.indexOf(':') >= 0)
				throw new IOException("Invalid bundled library " + name);

			File executable = Platform.process().executable();
			if (executable == null || !executable.isAbsolute() || executable.getParentFile() == null)
				throw new IOException("Cannot locate the executable");

			name = new File(executable.getParentFile(), "native/" + file).getPath();
		}
		else if ((name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) && !new File(name).isAbsolute())
			throw new IOException("Expected a library name, absolute path or ./native/ file");

		NativeLibraries libraries = Platform.libraries();
		long handle = libraries.load(name);
		if (handle == 0)
			throw new IOException("Could not load native library " + name);

		return new NativeLibrary(libraries, handle);
	}

	private static void checkName(String name) throws IOException
	{
		if (name == null || name.length() == 0 || name.indexOf((char) 0) >= 0)
			throw new IOException("Invalid native library or function name");
	}

	private void checkOpen() throws IOException
	{
		if (handle == 0)
			throw new IOException("Native library is closed");
	}

	public NativeFunction function(String name) throws IOException
	{
		return new NativeFunction(this, address(name));
	}

	private long address(String name) throws IOException
	{
		checkOpen();
		checkName(name);

		long address = libraries.function(handle, name);
		if (address == 0)
			throw new IOException("Could not find native function " + name);

		return address;
	}

	long call(long address, long a, long b, long c, long d, long e, long f) throws IOException
	{
		checkOpen();

		calls++;
		try
		{
			return libraries.call(address, a, b, c, d, e, f);
		}
		finally
		{
			calls--;
		}
	}

	public void close() throws IOException
	{
		if (calls != 0)
			throw new IOException("Native library is in use");

		if (handle != 0)
		{
			libraries.close(handle);
			handle = 0;
		}
	}
}

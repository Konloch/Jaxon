package kernel.windows;

import java.io.IOException;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class WinPath
{
	private static class Value
	{
		int hive, type = 2;
		String key, raw = "";

		Value(int hive, String key) throws IOException
		{
			this.hive = hive;
			this.key = key;
			long handle = open(1);

			try
			{
				char[] name = WinServices.wide("Path");
				int[] kind = new int[1], size = new int[1];
				int code = WinBindings.regQueryValueExW(handle, MAGIC.addr(name[0]), 0, MAGIC.addr(kind[0]), 0, MAGIC.addr(size[0]));
				if(code == 2)
					return;

				if(code != 0 || (kind[0] != 1 && kind[0] != 2) || size[0] < 0 || size[0] > 131072)
					throw new IOException("Invalid registry PATH");

				char[] data = new char[size[0] / 2 + 1];
				if(WinBindings.regQueryValueExW(handle, MAGIC.addr(name[0]), 0, MAGIC.addr(kind[0]), MAGIC.addr(data[0]), MAGIC.addr(size[0])) != 0)
					throw new IOException("Could not read registry PATH");

				int n = 0;
				while(n < data.length && data[n] != 0)
					n++;

				raw = new String(data, n);
				type = kind[0];
			}
			finally
			{
				WinBindings.regCloseKey(handle);
			}
		}

		long open(int access) throws IOException
		{
			char[] path = WinServices.wide(key);
			long[] handle = new long[1];
			if(WinBindings.regOpenKeyExW(hive, MAGIC.addr(path[0]), 0, access, MAGIC.addr(handle[0])) != 0)
				throw new IOException("Cannot open registry key " + key);

			return handle[0];
		}

		void write(String value) throws IOException
		{
			long handle = open(3);

			try
			{
				char[] name = WinServices.wide("Path"), data = WinServices.wide(value);
				int code = value.length() == 0 ? WinBindings.regDeleteValueW(handle, MAGIC.addr(name[0])) :
						WinBindings.regSetValueExW(handle, MAGIC.addr(name[0]), 0, type, MAGIC.addr(data[0]), data.length * 2);
				if(code != 0)
					throw new IOException("Could not update registry PATH");
			}
			finally
			{
				WinBindings.regCloseKey(handle);
			}
		}
	}

	static boolean matches(String entry, String bin)
	{
		int start = 0, end = entry.length();
		while(start < end && (entry.charAt(start) <= ' ' || entry.charAt(start) == '"'))
			start++;

		while(end > start && (entry.charAt(end - 1) <= ' ' || entry.charAt(end - 1) == '"'))
			end--;

		if(start == end)
			return false;

		char[] raw = WinServices.wide(entry.substring(start, end));
		int size = WinBindings.expandEnvironmentStringsW(MAGIC.addr(raw[0]), 0, 0);
		if(size < 2 || size > 32768)
			return false;

		char[] full = new char[size];
		if(WinBindings.expandEnvironmentStringsW(MAGIC.addr(raw[0]), MAGIC.addr(full[0]), size) != size)
			return false;

		int n = size - 1;
		for(int i = 0; i < n; i++)
			if(full[i] == '/')
				full[i] = '\\';

		while(n > 0 && full[n - 1] == '\\')
			n--;

		char[] target = WinServices.wide(bin);
		return WinBindings.compareStringOrdinal(MAGIC.addr(full[0]), n, MAGIC.addr(target[0]), bin.length(), 1) == 2;
	}

	private static Value path(boolean machine) throws IOException
	{
		if (machine)
			return new Value(0x80000002, "SYSTEM\\CurrentControlSet\\Control\\Session Manager\\Environment");

		return new Value(0x80000001, "Environment");
	}

	static String read(boolean machine) throws IOException
	{
		return path(machine).raw;
	}

	static void write(boolean machine, String expected, String value) throws IOException
	{
		Value current = path(machine);
		if (!current.raw.equals(expected))
			throw new IOException("Registry PATH changed during update");

		current.write(value);
	}
}

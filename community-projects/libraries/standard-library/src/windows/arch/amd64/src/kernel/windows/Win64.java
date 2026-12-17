package kernel.windows;

import rte.WinFile;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Win64
{
	private static long GetProcessHeap, HeapAlloc, ExitProcess, GetCommandLineW, GetStdHandle, WriteFile;
	private static long LoadLibraryA, GetProcAddress, LocalFree, CommandLineToArgvW;
	private static long MessageBoxW;
	private static long heap, output;

	@SJC.WinDLL
	private static native long GetProcessHeap();
	@SJC.WinDLL
	private static native long HeapAlloc(long heap, int flags, long size);
	@SJC.WinDLL
	private static native void ExitProcess(int status);
	@SJC.WinDLL
	private static native long GetCommandLineW();
	@SJC.WinDLL
	private static native long GetStdHandle(int which);
	@SJC.WinDLL
	private static native int WriteFile(long handle, long buffer, int size, long count, long overlapped);
	@SJC.WinDLL
	private static native long LoadLibraryA(long name);
	@SJC.WinDLL
	private static native long GetProcAddress(long module, long name);
	@SJC.WinDLL
	private static native long LocalFree(long address);
	@SJC.WinDLL
	private static native long CommandLineToArgvW(long command, long count);
	@SJC.WinDLL
	private static native int MessageBoxW(long window, long message, long caption, int flags);

	private static void init()
	{
		if (GetProcessHeap != 0)
			return;

		long table = MAGIC.imageBase - 0xE00;
		GetProcessHeap = MAGIC.rMem64(table);
		HeapAlloc = MAGIC.rMem64(table + 8);
		ExitProcess = MAGIC.rMem64(table + 16);
		GetCommandLineW = MAGIC.rMem64(table + 24);
		GetStdHandle = MAGIC.rMem64(table + 32);
		WriteFile = MAGIC.rMem64(table + 40);
		LoadLibraryA = MAGIC.rMem64(table + 48);
		GetProcAddress = MAGIC.rMem64(table + 56);
		LocalFree = MAGIC.rMem64(table + 64);
		CommandLineToArgvW = MAGIC.rMem64(table + 80);

		heap = GetProcessHeap();
		output = GetStdHandle(-11);
	}

	public static long allocate(int size)
	{
		init();
		long address = HeapAlloc(heap, 8, size); //HEAP_ZERO_MEMORY
		if (address == 0)
			ExitProcess(-1);

		return address;
	}

	public static void exit(int status)
	{
		init();
		ExitProcess(status);
	}

	public static void print(int c)
	{
		init();
		int written = 0;
		WriteFile(output, MAGIC.addr(c), 1, MAGIC.addr(written), 0);
	}

	public static String[] getCommandLineArgs()
	{
		init();
		long command = GetCommandLineW();
		String[] simple = simpleArguments(command);

		if (simple != null)
			return simple;

		if (CommandLineToArgvW == 0)
		{
			CommandLineToArgvW = loadFunction(loadLibrary("shell32.dll"), "CommandLineToArgvW");

			if (CommandLineToArgvW == 0)
				throw new RuntimeException("Could not load CommandLineToArgvW");
		}

		int count = 0;
		long argv = CommandLineToArgvW(command, MAGIC.addr(count));

		if (argv == 0)
			throw new RuntimeException("Could not read Windows command line");

		try
		{
			String[] args = new String[count - 1];
			for (int i = 1; i < count; i++)
			{
				long address = MAGIC.rMem64(argv + (long) i * 8);
				StringBuilder arg = new StringBuilder();
				int c;
				while ((c = MAGIC.rMem16(address)) != 0)
				{
					arg.append((char) c);
					address += 2;
				}

				args[i - 1] = arg.toString();
			}

			return args;
		}
		finally
		{
			LocalFree(argv);
		}
	}

	private static String[] simpleArguments(long command)
	{
		int c = MAGIC.rMem16(command);

		if (c <= 32)
			return null;

		// Skip the executable name. Leave quoting in the argument list to Windows.
		if (c == '"')
		{
			command += 2;
			while ((c = MAGIC.rMem16(command)) != '"')
			{
				if (c == 0)
					return null;

				command += 2;
			}

			command += 2;
			c = MAGIC.rMem16(command);

			if (c > 32)
				return null;
		}
		else
		{
			while (c > 32)
			{
				if (c == '"')
					return null;

				command += 2;
				c = MAGIC.rMem16(command);
			}
		}

		int count = 0;
		boolean word = false;
		for (long p = command; (c = MAGIC.rMem16(p)) != 0; p += 2)
		{
			if (c == '"' || c < 32 && c != '\t')
				return null;

			if (c > 32 && !word)
				count++;

			word = c > 32;
		}

		String[] args = new String[count];
		for (int i = 0; i < count; i++)
		{
			while (MAGIC.rMem16(command) <= 32)
				command += 2;

			StringBuilder arg = new StringBuilder();
			while ((c = MAGIC.rMem16(command)) > 32)
			{
				arg.append((char) c);
				command += 2;
			}

			args[i] = arg.toString();
		}

		return args;
	}

	private static byte[] name(String text)
	{
		byte[] result = new byte[text.length() + 1];
		for (int i = 0; i < text.length(); i++)
			result[i] = (byte) text.charAt(i);

		return result;
	}

	public static long loadLibrary(String dllName)
	{
		init();
		byte[] dll = name(dllName);
		return LoadLibraryA(MAGIC.addr(dll[0]));
	}

	public static long loadFunction(long handle, String fctName)
	{
		if (handle == 0)
			return 0;

		byte[] function = name(fctName);
		return GetProcAddress(handle, MAGIC.addr(function[0]));
	}

	public static boolean createDirectory(String path)
	{
		return WinFile.mkdir(path);
	}

	public static boolean deleteFile(String path)
	{
		return WinFile.delete(path, false);
	}

	public static boolean deleteDirectory(String path)
	{
		return WinFile.delete(path, true);
	}

	public static void showMessageBox(String title, String message)
	{
		if (MessageBoxW == 0)
		{
			MessageBoxW = loadFunction(loadLibrary("user32.dll"), "MessageBoxW");
			if (MessageBoxW == 0)
				throw new RuntimeException("Could not load MessageBoxW");
		}

		char[] caption = new char[title.length() + 1], text = new char[message.length() + 1];
		title.getChars(0, title.length(), caption, 0);
		message.getChars(0, message.length(), text, 0);
		MessageBoxW(0, MAGIC.addr(text[0]), MAGIC.addr(caption[0]), 0);
	}

	public static boolean rename(String from, String to)
	{
		return WinFile.rename(from, to);
	}
}

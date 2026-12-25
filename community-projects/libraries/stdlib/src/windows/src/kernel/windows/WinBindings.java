package kernel.windows;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class WinBindings
{
	// The library loader must work before the first @Import can resolve.
	private static long kernel32;

	private static long kernel32()
	{
		if (kernel32 == 0)
			kernel32 = WinNative.library("kernel32.dll");

		return kernel32;
	}

	static long loadLibraryExW(long path, int flags)
	{
		if (WinNative.LoadLibraryExW == 0)
			WinNative.LoadLibraryExW = WinNative.function(kernel32(), "LoadLibraryExW");

		return (long) WinNative.LoadLibraryExW(WinNative.pointer(path), WinNative.pointer(0), flags);
	}

	static long getProcAddress(long module, long name)
	{
		if (WinNative.GetProcAddress == 0)
			WinNative.GetProcAddress = WinNative.function(kernel32(), "GetProcAddress");

		return (long) WinNative.GetProcAddress(WinNative.pointer(module), WinNative.pointer(name));
	}

	static int freeLibrary(long module)
	{
		if (WinNative.FreeLibrary == 0)
			WinNative.FreeLibrary = WinNative.function(kernel32(), "FreeLibrary");

		return WinNative.FreeLibrary(WinNative.pointer(module));
	}

	static int getModuleFileNameW(long module, long buffer, int size)
	{
		return WinNative.GetModuleFileNameW(WinNative.pointer(module), WinNative.pointer(buffer), size);
	}

	@Import("kernel32.dll", "GetCurrentProcessId")
	static native int getCurrentProcessId();

	static int getEnvironmentVariableW(long name, long buffer, int size)
	{
		return WinNative.GetEnvironmentVariableW(WinNative.pointer(name), WinNative.pointer(buffer), size);
	}

	static long getStdHandle(int which)
	{
		return (long) WinNative.GetStdHandle(which);
	}

	static int readFile(long handle, long buffer, int length, long count, long overlapped)
	{
		// Resolving GetLastError after a failed read can overwrite the error code.
		if (WinNative.GetLastError == 0)
			WinNative.GetLastError = WinNative.function(kernel32(), "GetLastError");

		if (WinNative.ReadFile(WinNative.pointer(handle), WinNative.pointer(buffer), length, WinNative.pointer(count), WinNative.pointer(overlapped)) != 0)
			return 0;

		return WinNative.GetLastError();
	}

	static int moveFileExW(long oldPath, long newPath, int flags)
	{
		if (WinNative.GetLastError == 0)
			WinNative.GetLastError = WinNative.function(kernel32(), "GetLastError");

		if (WinNative.MoveFileExW(WinNative.pointer(oldPath), WinNative.pointer(newPath), flags) != 0)
			return 0;

		return WinNative.GetLastError();
	}

	static long createFileW(long path, int access, int share, long security, int creation, int flags, long template)
	{
		return (long) WinNative.CreateFileW(WinNative.pointer(path), access, share, WinNative.pointer(security), creation, flags, WinNative.pointer(template));
	}

	static int closeHandle(long handle)
	{
		return WinNative.CloseHandle(WinNative.pointer(handle));
	}

	static int copyFileW(long source, long destination, int exclusive)
	{
		return WinNative.CopyFileW(WinNative.pointer(source), WinNative.pointer(destination), exclusive);
	}

	static int getFileAttributesW(long path)
	{
		return WinNative.GetFileAttributesW(WinNative.pointer(path));
	}

	static int getFinalPathNameByHandleW(long handle, long path, int length, int flags)
	{
		return WinNative.GetFinalPathNameByHandleW(WinNative.pointer(handle), WinNative.pointer(path), length, flags);
	}

	static long createMutexW(long security, int owner, long name)
	{
		return (long) WinNative.CreateMutexW(WinNative.pointer(security), owner, WinNative.pointer(name));
	}

	static int waitForSingleObject(long handle, int timeout)
	{
		return WinNative.WaitForSingleObject(WinNative.pointer(handle), timeout);
	}

	static int getExitCodeProcess(long process, long code)
	{
		return WinNative.GetExitCodeProcess(WinNative.pointer(process), WinNative.pointer(code));
	}

	static int releaseMutex(long handle)
	{
		return WinNative.ReleaseMutex(WinNative.pointer(handle));
	}

	static int setFileInformationByHandle(long handle, int kind, long buffer, int size)
	{
		return WinNative.SetFileInformationByHandle(WinNative.pointer(handle), kind, WinNative.pointer(buffer), size);
	}

	static int createProcessW(long program, long command, long security, long threadSecurity, int inherit, int flags, long environment, long directory, long startup, long info)
	{
		return WinNative.CreateProcessW(WinNative.pointer(program), WinNative.pointer(command), WinNative.pointer(security), WinNative.pointer(threadSecurity), inherit, flags, WinNative.pointer(environment), WinNative.pointer(directory), WinNative.pointer(startup), WinNative.pointer(info));
	}

	static int getSystemDirectoryW(long path, int size)
	{
		return WinNative.GetSystemDirectoryW(WinNative.pointer(path), size);
	}

	static int setEnvironmentVariableW(long name, long value)
	{
		return WinNative.SetEnvironmentVariableW(WinNative.pointer(name), WinNative.pointer(value));
	}

	static int expandEnvironmentStringsW(long text, long buffer, int length)
	{
		return WinNative.ExpandEnvironmentStringsW(WinNative.pointer(text), WinNative.pointer(buffer), length);
	}

	static int lcMapStringW(int locale, int flags, long text, int length, long buffer, int size)
	{
		return WinNative.LCMapStringW(locale, flags, WinNative.pointer(text), length, WinNative.pointer(buffer), size);
	}

	static int compareStringOrdinal(long a, int na, long b, int nb, int ignoreCase)
	{
		return WinNative.CompareStringOrdinal(WinNative.pointer(a), na, WinNative.pointer(b), nb, ignoreCase);
	}

	static int regOpenKeyExW(long hive, long path, int options, int access, long result)
	{
		return WinNative.RegOpenKeyExW(WinNative.pointer(hive), WinNative.pointer(path), options, access, WinNative.pointer(result));
	}

	static int regQueryValueExW(long key, long name, long reserved, long type, long data, long size)
	{
		return WinNative.RegQueryValueExW(WinNative.pointer(key), WinNative.pointer(name), WinNative.pointer(reserved), WinNative.pointer(type), WinNative.pointer(data), WinNative.pointer(size));
	}

	static int regSetValueExW(long key, long name, int reserved, int type, long data, int size)
	{
		return WinNative.RegSetValueExW(WinNative.pointer(key), WinNative.pointer(name), reserved, type, WinNative.pointer(data), size);
	}

	static int regDeleteValueW(long key, long name)
	{
		return WinNative.RegDeleteValueW(WinNative.pointer(key), WinNative.pointer(name));
	}

	static int regCloseKey(long key)
	{
		return WinNative.RegCloseKey(WinNative.pointer(key));
	}

	static long sendMessageTimeoutW(long window, int message, long w, long l, int flags, int timeout, long result)
	{
		return (long) WinNative.SendMessageTimeoutW(WinNative.pointer(window), message, WinNative.pointer(w), WinNative.pointer(l), flags, timeout, WinNative.pointer(result));
	}

	static long winHttpOpen(long agent, int proxy, long server, long bypass, int flags)
	{
		return (long) WinNative.WinHttpOpen(WinNative.pointer(agent), proxy, WinNative.pointer(server), WinNative.pointer(bypass), flags);
	}

	static long winHttpConnect(long session, long host, int port, int reserved)
	{
		return (long) WinNative.WinHttpConnect(WinNative.pointer(session), WinNative.pointer(host), port, reserved);
	}

	static long winHttpOpenRequest(long connection, long method, long path, long version, long referer, long accept, int flags)
	{
		return (long) WinNative.WinHttpOpenRequest(WinNative.pointer(connection), WinNative.pointer(method), WinNative.pointer(path), WinNative.pointer(version), WinNative.pointer(referer), WinNative.pointer(accept), flags);
	}

	static int winHttpSetOption(long request, int option, long buffer, int length)
	{
		return WinNative.WinHttpSetOption(WinNative.pointer(request), option, WinNative.pointer(buffer), length);
	}

	static int winHttpSendRequest(long request, long headers, int length, long optional, int size, int total, long context)
	{
		return WinNative.WinHttpSendRequest(WinNative.pointer(request), WinNative.pointer(headers), length, WinNative.pointer(optional), size, total, WinNative.pointer(context));
	}

	static int winHttpReceiveResponse(long request, long reserved)
	{
		return WinNative.WinHttpReceiveResponse(WinNative.pointer(request), WinNative.pointer(reserved));
	}

	static int winHttpQueryHeaders(long request, int info, long name, long buffer, long length, long index)
	{
		return WinNative.WinHttpQueryHeaders(WinNative.pointer(request), info, WinNative.pointer(name), WinNative.pointer(buffer), WinNative.pointer(length), WinNative.pointer(index));
	}

	static int winHttpReadData(long request, long buffer, int length, long count)
	{
		return WinNative.WinHttpReadData(WinNative.pointer(request), WinNative.pointer(buffer), length, WinNative.pointer(count));
	}

	static int winHttpCloseHandle(long handle)
	{
		return WinNative.WinHttpCloseHandle(WinNative.pointer(handle));
	}

	static int winHttpSetTimeouts(long session, int resolve, int connect, int send, int receive)
	{
		return WinNative.WinHttpSetTimeouts(WinNative.pointer(session), resolve, connect, send, receive);
	}
}

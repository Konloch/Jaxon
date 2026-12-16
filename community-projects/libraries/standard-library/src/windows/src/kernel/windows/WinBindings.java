package kernel.windows;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class WinBindings
{
	private static long kernel32, advapi32, user32, winhttp;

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
		if (WinNative.GetModuleFileNameW == 0)
			WinNative.GetModuleFileNameW = WinNative.function(kernel32(), "GetModuleFileNameW");

		return WinNative.GetModuleFileNameW(WinNative.pointer(module), WinNative.pointer(buffer), size);
	}

	static int getCurrentProcessId()
	{
		if (WinNative.GetCurrentProcessId == 0)
			WinNative.GetCurrentProcessId = WinNative.function(kernel32(), "GetCurrentProcessId");

		return WinNative.GetCurrentProcessId();
	}

	static int getEnvironmentVariableW(long name, long buffer, int size)
	{
		if (WinNative.GetEnvironmentVariableW == 0)
			WinNative.GetEnvironmentVariableW = WinNative.function(kernel32(), "GetEnvironmentVariableW");

		return WinNative.GetEnvironmentVariableW(WinNative.pointer(name), WinNative.pointer(buffer), size);
	}

	static long getStdHandle(int which)
	{
		if (WinNative.GetStdHandle == 0)
			WinNative.GetStdHandle = WinNative.function(kernel32(), "GetStdHandle");

		return (long) WinNative.GetStdHandle(which);
	}

	static int readFile(long handle, long buffer, int length, long count, long overlapped)
	{
		if (WinNative.GetLastError == 0)
			WinNative.GetLastError = WinNative.function(kernel32(), "GetLastError");

		if (WinNative.ReadFile == 0)
			WinNative.ReadFile = WinNative.function(kernel32(), "ReadFile");

		if (WinNative.ReadFile(WinNative.pointer(handle), WinNative.pointer(buffer), length, WinNative.pointer(count), WinNative.pointer(overlapped)) != 0)
			return 0;

		return WinNative.GetLastError();
	}

	static int moveFileExW(long oldPath, long newPath, int flags)
	{
		if (WinNative.MoveFileExW == 0)
			WinNative.MoveFileExW = WinNative.function(kernel32(), "MoveFileExW");

		return WinNative.MoveFileExW(WinNative.pointer(oldPath), WinNative.pointer(newPath), flags);
	}

	static long createFileW(long path, int access, int share, long security, int creation, int flags, long template)
	{
		if (WinNative.CreateFileW == 0)
			WinNative.CreateFileW = WinNative.function(kernel32(), "CreateFileW");

		return (long) WinNative.CreateFileW(WinNative.pointer(path), access, share, WinNative.pointer(security), creation, flags, WinNative.pointer(template));
	}

	static int closeHandle(long handle)
	{
		if (WinNative.CloseHandle == 0)
			WinNative.CloseHandle = WinNative.function(kernel32(), "CloseHandle");

		return WinNative.CloseHandle(WinNative.pointer(handle));
	}

	static int copyFileW(long source, long destination, int exclusive)
	{
		if (WinNative.CopyFileW == 0)
			WinNative.CopyFileW = WinNative.function(kernel32(), "CopyFileW");

		return WinNative.CopyFileW(WinNative.pointer(source), WinNative.pointer(destination), exclusive);
	}

	static int getFileAttributesW(long path)
	{
		if (WinNative.GetFileAttributesW == 0)
			WinNative.GetFileAttributesW = WinNative.function(kernel32(), "GetFileAttributesW");

		return WinNative.GetFileAttributesW(WinNative.pointer(path));
	}

	static int getFinalPathNameByHandleW(long handle, long path, int length, int flags)
	{
		if (WinNative.GetFinalPathNameByHandleW == 0)
			WinNative.GetFinalPathNameByHandleW = WinNative.function(kernel32(), "GetFinalPathNameByHandleW");

		return WinNative.GetFinalPathNameByHandleW(WinNative.pointer(handle), WinNative.pointer(path), length, flags);
	}

	static long createMutexW(long security, int owner, long name)
	{
		if (WinNative.CreateMutexW == 0)
			WinNative.CreateMutexW = WinNative.function(kernel32(), "CreateMutexW");

		return (long) WinNative.CreateMutexW(WinNative.pointer(security), owner, WinNative.pointer(name));
	}

	static int waitForSingleObject(long handle, int timeout)
	{
		if (WinNative.WaitForSingleObject == 0)
			WinNative.WaitForSingleObject = WinNative.function(kernel32(), "WaitForSingleObject");

		return WinNative.WaitForSingleObject(WinNative.pointer(handle), timeout);
	}

	static int getExitCodeProcess(long process, long code)
	{
		if (WinNative.GetExitCodeProcess == 0)
			WinNative.GetExitCodeProcess = WinNative.function(kernel32(), "GetExitCodeProcess");

		return WinNative.GetExitCodeProcess(WinNative.pointer(process), WinNative.pointer(code));
	}

	static int releaseMutex(long handle)
	{
		if (WinNative.ReleaseMutex == 0)
			WinNative.ReleaseMutex = WinNative.function(kernel32(), "ReleaseMutex");

		return WinNative.ReleaseMutex(WinNative.pointer(handle));
	}

	static int setFileInformationByHandle(long handle, int kind, long buffer, int size)
	{
		if (WinNative.SetFileInformationByHandle == 0)
			WinNative.SetFileInformationByHandle = WinNative.function(kernel32(), "SetFileInformationByHandle");

		return WinNative.SetFileInformationByHandle(WinNative.pointer(handle), kind, WinNative.pointer(buffer), size);
	}

	static int createProcessW(long program, long command, long security, long threadSecurity, int inherit, int flags, long environment, long directory, long startup, long info)
	{
		if (WinNative.CreateProcessW == 0)
			WinNative.CreateProcessW = WinNative.function(kernel32(), "CreateProcessW");

		return WinNative.CreateProcessW(WinNative.pointer(program), WinNative.pointer(command), WinNative.pointer(security), WinNative.pointer(threadSecurity), inherit, flags, WinNative.pointer(environment), WinNative.pointer(directory), WinNative.pointer(startup), WinNative.pointer(info));
	}

	static int getSystemDirectoryW(long path, int size)
	{
		if (WinNative.GetSystemDirectoryW == 0)
			WinNative.GetSystemDirectoryW = WinNative.function(kernel32(), "GetSystemDirectoryW");

		return WinNative.GetSystemDirectoryW(WinNative.pointer(path), size);
	}

	static int setEnvironmentVariableW(long name, long value)
	{
		if (WinNative.SetEnvironmentVariableW == 0)
			WinNative.SetEnvironmentVariableW = WinNative.function(kernel32(), "SetEnvironmentVariableW");

		return WinNative.SetEnvironmentVariableW(WinNative.pointer(name), WinNative.pointer(value));
	}

	static int expandEnvironmentStringsW(long text, long buffer, int length)
	{
		if (WinNative.ExpandEnvironmentStringsW == 0)
			WinNative.ExpandEnvironmentStringsW = WinNative.function(kernel32(), "ExpandEnvironmentStringsW");

		return WinNative.ExpandEnvironmentStringsW(WinNative.pointer(text), WinNative.pointer(buffer), length);
	}

	static int lcMapStringW(int locale, int flags, long text, int length, long buffer, int size)
	{
		if (WinNative.LCMapStringW == 0)
			WinNative.LCMapStringW = WinNative.function(kernel32(), "LCMapStringW");

		return WinNative.LCMapStringW(locale, flags, WinNative.pointer(text), length, WinNative.pointer(buffer), size);
	}

	static int compareStringOrdinal(long a, int na, long b, int nb, int ignoreCase)
	{
		if (WinNative.CompareStringOrdinal == 0)
			WinNative.CompareStringOrdinal = WinNative.function(kernel32(), "CompareStringOrdinal");

		return WinNative.CompareStringOrdinal(WinNative.pointer(a), na, WinNative.pointer(b), nb, ignoreCase);
	}

	private static long advapi32()
	{
		if (advapi32 == 0)
			advapi32 = WinNative.library("advapi32.dll");

		return advapi32;
	}

	static int regOpenKeyExW(long hive, long path, int options, int access, long result)
	{
		if (WinNative.RegOpenKeyExW == 0)
			WinNative.RegOpenKeyExW = WinNative.function(advapi32(), "RegOpenKeyExW");

		return WinNative.RegOpenKeyExW(WinNative.pointer(hive), WinNative.pointer(path), options, access, WinNative.pointer(result));
	}

	static int regQueryValueExW(long key, long name, long reserved, long type, long data, long size)
	{
		if (WinNative.RegQueryValueExW == 0)
			WinNative.RegQueryValueExW = WinNative.function(advapi32(), "RegQueryValueExW");

		return WinNative.RegQueryValueExW(WinNative.pointer(key), WinNative.pointer(name), WinNative.pointer(reserved), WinNative.pointer(type), WinNative.pointer(data), WinNative.pointer(size));
	}

	static int regSetValueExW(long key, long name, int reserved, int type, long data, int size)
	{
		if (WinNative.RegSetValueExW == 0)
			WinNative.RegSetValueExW = WinNative.function(advapi32(), "RegSetValueExW");

		return WinNative.RegSetValueExW(WinNative.pointer(key), WinNative.pointer(name), reserved, type, WinNative.pointer(data), size);
	}

	static int regDeleteValueW(long key, long name)
	{
		if (WinNative.RegDeleteValueW == 0)
			WinNative.RegDeleteValueW = WinNative.function(advapi32(), "RegDeleteValueW");

		return WinNative.RegDeleteValueW(WinNative.pointer(key), WinNative.pointer(name));
	}

	static int regCloseKey(long key)
	{
		if (WinNative.RegCloseKey == 0)
			WinNative.RegCloseKey = WinNative.function(advapi32(), "RegCloseKey");

		return WinNative.RegCloseKey(WinNative.pointer(key));
	}

	private static long user32()
	{
		if (user32 == 0)
			user32 = WinNative.library("user32.dll");

		return user32;
	}

	static long sendMessageTimeoutW(long window, int message, long w, long l, int flags, int timeout, long result)
	{
		if (WinNative.SendMessageTimeoutW == 0)
			WinNative.SendMessageTimeoutW = WinNative.function(user32(), "SendMessageTimeoutW");

		return (long) WinNative.SendMessageTimeoutW(WinNative.pointer(window), message, WinNative.pointer(w), WinNative.pointer(l), flags, timeout, WinNative.pointer(result));
	}

	private static long winhttp()
	{
		if (winhttp == 0)
			winhttp = WinNative.library("winhttp.dll");

		return winhttp;
	}

	static long winHttpOpen(long agent, int proxy, long server, long bypass, int flags)
	{
		if (WinNative.WinHttpOpen == 0)
			WinNative.WinHttpOpen = WinNative.function(winhttp(), "WinHttpOpen");

		return (long) WinNative.WinHttpOpen(WinNative.pointer(agent), proxy, WinNative.pointer(server), WinNative.pointer(bypass), flags);
	}

	static long winHttpConnect(long session, long host, int port, int reserved)
	{
		if (WinNative.WinHttpConnect == 0)
			WinNative.WinHttpConnect = WinNative.function(winhttp(), "WinHttpConnect");

		return (long) WinNative.WinHttpConnect(WinNative.pointer(session), WinNative.pointer(host), port, reserved);
	}

	static long winHttpOpenRequest(long connection, long method, long path, long version, long referer, long accept, int flags)
	{
		if (WinNative.WinHttpOpenRequest == 0)
			WinNative.WinHttpOpenRequest = WinNative.function(winhttp(), "WinHttpOpenRequest");

		return (long) WinNative.WinHttpOpenRequest(WinNative.pointer(connection), WinNative.pointer(method), WinNative.pointer(path), WinNative.pointer(version), WinNative.pointer(referer), WinNative.pointer(accept), flags);
	}

	static int winHttpSendRequest(long request, long headers, int length, long optional, int size, int total, long context)
	{
		if (WinNative.WinHttpSendRequest == 0)
			WinNative.WinHttpSendRequest = WinNative.function(winhttp(), "WinHttpSendRequest");

		return WinNative.WinHttpSendRequest(WinNative.pointer(request), WinNative.pointer(headers), length, WinNative.pointer(optional), size, total, WinNative.pointer(context));
	}

	static int winHttpReceiveResponse(long request, long reserved)
	{
		if (WinNative.WinHttpReceiveResponse == 0)
			WinNative.WinHttpReceiveResponse = WinNative.function(winhttp(), "WinHttpReceiveResponse");

		return WinNative.WinHttpReceiveResponse(WinNative.pointer(request), WinNative.pointer(reserved));
	}

	static int winHttpQueryHeaders(long request, int info, long name, long buffer, long length, long index)
	{
		if (WinNative.WinHttpQueryHeaders == 0)
			WinNative.WinHttpQueryHeaders = WinNative.function(winhttp(), "WinHttpQueryHeaders");

		return WinNative.WinHttpQueryHeaders(WinNative.pointer(request), info, WinNative.pointer(name), WinNative.pointer(buffer), WinNative.pointer(length), WinNative.pointer(index));
	}

	static int winHttpReadData(long request, long buffer, int length, long count)
	{
		if (WinNative.WinHttpReadData == 0)
			WinNative.WinHttpReadData = WinNative.function(winhttp(), "WinHttpReadData");

		return WinNative.WinHttpReadData(WinNative.pointer(request), WinNative.pointer(buffer), length, WinNative.pointer(count));
	}

	static int winHttpCloseHandle(long handle)
	{
		if (WinNative.WinHttpCloseHandle == 0)
			WinNative.WinHttpCloseHandle = WinNative.function(winhttp(), "WinHttpCloseHandle");

		return WinNative.WinHttpCloseHandle(WinNative.pointer(handle));
	}

	static int winHttpSetTimeouts(long session, int resolve, int connect, int send, int receive)
	{
		if (WinNative.WinHttpSetTimeouts == 0)
			WinNative.WinHttpSetTimeouts = WinNative.function(winhttp(), "WinHttpSetTimeouts");

		return WinNative.WinHttpSetTimeouts(WinNative.pointer(session), resolve, connect, send, receive);
	}
}

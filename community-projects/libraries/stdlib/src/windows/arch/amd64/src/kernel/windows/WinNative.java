package kernel.windows;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class WinNative
{
	static long pointer(long value)
	{
		return value;
	}

	static long library(String name)
	{
		return Win64.loadLibrary(name);
	}

	static long function(long library, String name)
	{
		long address = Win64.loadFunction(pointer(library), name);
		if (address == 0)
			throw new RuntimeException("Could not load " + name);

		return address;
	}

	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		invoke = address;
		return invoke(a, b, c, d, e, f);
	}

	private static long invoke;
	private static native long invoke(long a, long b, long c, long d, long e, long f);

	static long LoadLibraryExW;
	static native long LoadLibraryExW(long path, long file, int flags);

	static long GetProcAddress;
	static native long GetProcAddress(long module, long name);

	static long FreeLibrary;
	static native int FreeLibrary(long module);

	@Import("kernel32.dll")
	static native int GetModuleFileNameW(long module, long buffer, int size);

	@Import("kernel32.dll")
	static native int GetEnvironmentVariableW(long name, long buffer, int size);

	@Import("kernel32.dll")
	static native long GetStdHandle(int which);

	static long GetLastError;
	static native int GetLastError();

	@Import("kernel32.dll")
	static native int ReadFile(long handle, long buffer, int length, long count, long overlapped);

	@Import("kernel32.dll")
	static native int MoveFileExW(long oldPath, long newPath, int flags);

	@Import("kernel32.dll")
	static native long CreateFileW(long path, int access, int share, long security, int creation, int flags, long template);

	@Import("kernel32.dll")
	static native int CloseHandle(long handle);

	@Import("kernel32.dll")
	static native int CopyFileW(long source, long destination, int exclusive);

	@Import("kernel32.dll")
	static native int GetFileAttributesW(long path);

	@Import("kernel32.dll")
	static native int GetFinalPathNameByHandleW(long handle, long path, int length, int flags);

	@Import("kernel32.dll")
	static native long CreateMutexW(long security, int owner, long name);

	@Import("kernel32.dll")
	static native int WaitForSingleObject(long handle, int timeout);

	@Import("kernel32.dll")
	static native int GetExitCodeProcess(long process, long code);

	@Import("kernel32.dll")
	static native int ReleaseMutex(long handle);

	@Import("kernel32.dll")
	static native int SetFileInformationByHandle(long handle, int kind, long buffer, int size);

	@Import("kernel32.dll")
	static native int CreateProcessW(long program, long command, long security, long threadSecurity, int inherit, int flags, long environment, long directory, long startup, long info);

	@Import("kernel32.dll")
	static native int GetSystemDirectoryW(long path, int size);

	@Import("kernel32.dll")
	static native int SetEnvironmentVariableW(long name, long value);

	@Import("kernel32.dll")
	static native int ExpandEnvironmentStringsW(long text, long buffer, int length);

	@Import("kernel32.dll")
	static native int LCMapStringW(int locale, int flags, long text, int length, long buffer, int size);

	@Import("kernel32.dll")
	static native int CompareStringOrdinal(long a, int na, long b, int nb, int ignoreCase);

	@Import("advapi32.dll")
	static native int RegOpenKeyExW(long hive, long path, int options, int access, long result);

	@Import("advapi32.dll")
	static native int RegQueryValueExW(long key, long name, long reserved, long type, long data, long size);

	@Import("advapi32.dll")
	static native int RegSetValueExW(long key, long name, int reserved, int type, long data, int size);

	@Import("advapi32.dll")
	static native int RegDeleteValueW(long key, long name);

	@Import("advapi32.dll")
	static native int RegCloseKey(long key);

	@Import("user32.dll")
	static native long SendMessageTimeoutW(long window, int message, long w, long l, int flags, int timeout, long result);

	@Import("winhttp.dll")
	static native long WinHttpOpen(long agent, int proxy, long server, long bypass, int flags);

	@Import("winhttp.dll")
	static native long WinHttpConnect(long session, long host, int port, int reserved);

	@Import("winhttp.dll")
	static native long WinHttpOpenRequest(long connection, long method, long path, long version, long referer, long accept, int flags);

	@Import("winhttp.dll")
	static native int WinHttpSetOption(long request, int option, long buffer, int length);

	@Import("winhttp.dll")
	static native int WinHttpSendRequest(long request, long headers, int length, long optional, int size, int total, long context);

	@Import("winhttp.dll")
	static native int WinHttpReceiveResponse(long request, long reserved);

	@Import("winhttp.dll")
	static native int WinHttpQueryHeaders(long request, int info, long name, long buffer, long length, long index);

	@Import("winhttp.dll")
	static native int WinHttpReadData(long request, long buffer, int length, long count);

	@Import("winhttp.dll")
	static native int WinHttpCloseHandle(long handle);

	@Import("winhttp.dll")
	static native int WinHttpSetTimeouts(long session, int resolve, int connect, int send, int receive);
}

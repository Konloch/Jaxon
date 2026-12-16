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
	@SJC.WinDLL
	private static native long invoke(long a, long b, long c, long d, long e, long f);

	static long LoadLibraryExW;
	@SJC.WinDLL
	static native long LoadLibraryExW(long path, long file, int flags);

	static long GetProcAddress;
	@SJC.WinDLL
	static native long GetProcAddress(long module, long name);

	static long FreeLibrary;
	@SJC.WinDLL
	static native int FreeLibrary(long module);

	static long GetModuleFileNameW;
	@SJC.WinDLL
	static native int GetModuleFileNameW(long module, long buffer, int size);

	static long GetCurrentProcessId;
	@SJC.WinDLL
	static native int GetCurrentProcessId();

	static long GetEnvironmentVariableW;
	@SJC.WinDLL
	static native int GetEnvironmentVariableW(long name, long buffer, int size);

	static long GetStdHandle;
	@SJC.WinDLL
	static native long GetStdHandle(int which);

	static long GetLastError;
	@SJC.WinDLL
	static native int GetLastError();

	static long ReadFile;
	@SJC.WinDLL
	static native int ReadFile(long handle, long buffer, int length, long count, long overlapped);

	static long MoveFileExW;
	@SJC.WinDLL
	static native int MoveFileExW(long oldPath, long newPath, int flags);

	static long CreateFileW;
	@SJC.WinDLL
	static native long CreateFileW(long path, int access, int share, long security, int creation, int flags, long template);

	static long CloseHandle;
	@SJC.WinDLL
	static native int CloseHandle(long handle);

	static long CopyFileW;
	@SJC.WinDLL
	static native int CopyFileW(long source, long destination, int exclusive);

	static long GetFileAttributesW;
	@SJC.WinDLL
	static native int GetFileAttributesW(long path);

	static long GetFinalPathNameByHandleW;
	@SJC.WinDLL
	static native int GetFinalPathNameByHandleW(long handle, long path, int length, int flags);

	static long CreateMutexW;
	@SJC.WinDLL
	static native long CreateMutexW(long security, int owner, long name);

	static long WaitForSingleObject;
	@SJC.WinDLL
	static native int WaitForSingleObject(long handle, int timeout);

	static long GetExitCodeProcess;
	@SJC.WinDLL
	static native int GetExitCodeProcess(long process, long code);

	static long ReleaseMutex;
	@SJC.WinDLL
	static native int ReleaseMutex(long handle);

	static long SetFileInformationByHandle;
	@SJC.WinDLL
	static native int SetFileInformationByHandle(long handle, int kind, long buffer, int size);

	static long CreateProcessW;
	@SJC.WinDLL
	static native int CreateProcessW(long program, long command, long security, long threadSecurity, int inherit, int flags, long environment, long directory, long startup, long info);

	static long GetSystemDirectoryW;
	@SJC.WinDLL
	static native int GetSystemDirectoryW(long path, int size);

	static long SetEnvironmentVariableW;
	@SJC.WinDLL
	static native int SetEnvironmentVariableW(long name, long value);

	static long ExpandEnvironmentStringsW;
	@SJC.WinDLL
	static native int ExpandEnvironmentStringsW(long text, long buffer, int length);

	static long LCMapStringW;
	@SJC.WinDLL
	static native int LCMapStringW(int locale, int flags, long text, int length, long buffer, int size);

	static long CompareStringOrdinal;
	@SJC.WinDLL
	static native int CompareStringOrdinal(long a, int na, long b, int nb, int ignoreCase);

	static long RegOpenKeyExW;
	@SJC.WinDLL
	static native int RegOpenKeyExW(long hive, long path, int options, int access, long result);

	static long RegQueryValueExW;
	@SJC.WinDLL
	static native int RegQueryValueExW(long key, long name, long reserved, long type, long data, long size);

	static long RegSetValueExW;
	@SJC.WinDLL
	static native int RegSetValueExW(long key, long name, int reserved, int type, long data, int size);

	static long RegDeleteValueW;
	@SJC.WinDLL
	static native int RegDeleteValueW(long key, long name);

	static long RegCloseKey;
	@SJC.WinDLL
	static native int RegCloseKey(long key);

	static long SendMessageTimeoutW;
	@SJC.WinDLL
	static native long SendMessageTimeoutW(long window, int message, long w, long l, int flags, int timeout, long result);

	static long WinHttpOpen;
	@SJC.WinDLL
	static native long WinHttpOpen(long agent, int proxy, long server, long bypass, int flags);

	static long WinHttpConnect;
	@SJC.WinDLL
	static native long WinHttpConnect(long session, long host, int port, int reserved);

	static long WinHttpOpenRequest;
	@SJC.WinDLL
	static native long WinHttpOpenRequest(long connection, long method, long path, long version, long referer, long accept, int flags);

	static long WinHttpSendRequest;
	@SJC.WinDLL
	static native int WinHttpSendRequest(long request, long headers, int length, long optional, int size, int total, long context);

	static long WinHttpReceiveResponse;
	@SJC.WinDLL
	static native int WinHttpReceiveResponse(long request, long reserved);

	static long WinHttpQueryHeaders;
	@SJC.WinDLL
	static native int WinHttpQueryHeaders(long request, int info, long name, long buffer, long length, long index);

	static long WinHttpReadData;
	@SJC.WinDLL
	static native int WinHttpReadData(long request, long buffer, int length, long count);

	static long WinHttpCloseHandle;
	@SJC.WinDLL
	static native int WinHttpCloseHandle(long handle);

	static long WinHttpSetTimeouts;
	@SJC.WinDLL
	static native int WinHttpSetTimeouts(long session, int resolve, int connect, int send, int receive);
}

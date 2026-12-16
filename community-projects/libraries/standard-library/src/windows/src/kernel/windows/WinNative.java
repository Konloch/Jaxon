package kernel.windows;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class WinNative
{
	static int pointer(long value)
	{
		return (int) value;
	}

	static long library(String name)
	{
		return (long) Win32.loadLibrary(name);
	}

	static int function(long library, String name)
	{
		int address = Win32.loadFunction(pointer(library), name);
		if (address == 0)
			throw new RuntimeException("Could not load " + name);

		return address;
	}

	static long call(long address, long a, long b, long c, long d, long e, long f)
	{
		int result = 0;

		//Save ESP in EBX so both cdecl and stdcall return to the same stack.
		MAGIC.inline(0x53, 0x89, 0xE3);
		MAGIC.inline(0x83, 0xE4, 0xF0, 0x83, 0xEC, 0x08);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, f);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, e);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, d);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, c);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, b);
		MAGIC.inline(0xFF, 0x75); MAGIC.inlineOffset(1, a);
		MAGIC.inline(0xFF, 0x55); MAGIC.inlineOffset(1, address);
		MAGIC.inline(0x89, 0xDC, 0x5B);
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, result);

		return (long) result & 0xFFFFFFFFL;
	}

	static int LoadLibraryExW;
	@SJC.WinDLL
	static native int LoadLibraryExW(int path, int file, int flags);

	static int GetProcAddress;
	@SJC.WinDLL
	static native int GetProcAddress(int module, int name);

	static int FreeLibrary;
	@SJC.WinDLL
	static native int FreeLibrary(int module);

	static int GetModuleFileNameW;
	@SJC.WinDLL
	static native int GetModuleFileNameW(int module, int buffer, int size);

	static int GetCurrentProcessId;
	@SJC.WinDLL
	static native int GetCurrentProcessId();

	static int GetEnvironmentVariableW;
	@SJC.WinDLL
	static native int GetEnvironmentVariableW(int name, int buffer, int size);

	static int GetStdHandle;
	@SJC.WinDLL
	static native int GetStdHandle(int which);

	static int GetLastError;
	@SJC.WinDLL
	static native int GetLastError();

	static int ReadFile;
	@SJC.WinDLL
	static native int ReadFile(int handle, int buffer, int length, int count, int overlapped);

	static int MoveFileExW;
	@SJC.WinDLL
	static native int MoveFileExW(int oldPath, int newPath, int flags);

	static int CreateFileW;
	@SJC.WinDLL
	static native int CreateFileW(int path, int access, int share, int security, int creation, int flags, int template);

	static int CloseHandle;
	@SJC.WinDLL
	static native int CloseHandle(int handle);

	static int CopyFileW;
	@SJC.WinDLL
	static native int CopyFileW(int source, int destination, int exclusive);

	static int GetFileAttributesW;
	@SJC.WinDLL
	static native int GetFileAttributesW(int path);

	static int GetFinalPathNameByHandleW;
	@SJC.WinDLL
	static native int GetFinalPathNameByHandleW(int handle, int path, int length, int flags);

	static int CreateMutexW;
	@SJC.WinDLL
	static native int CreateMutexW(int security, int owner, int name);

	static int WaitForSingleObject;
	@SJC.WinDLL
	static native int WaitForSingleObject(int handle, int timeout);

	static int GetExitCodeProcess;
	@SJC.WinDLL
	static native int GetExitCodeProcess(int process, int code);

	static int ReleaseMutex;
	@SJC.WinDLL
	static native int ReleaseMutex(int handle);

	static int SetFileInformationByHandle;
	@SJC.WinDLL
	static native int SetFileInformationByHandle(int handle, int kind, int buffer, int size);

	static int CreateProcessW;
	@SJC.WinDLL
	static native int CreateProcessW(int program, int command, int security, int threadSecurity, int inherit, int flags, int environment, int directory, int startup, int info);

	static int GetSystemDirectoryW;
	@SJC.WinDLL
	static native int GetSystemDirectoryW(int path, int size);

	static int SetEnvironmentVariableW;
	@SJC.WinDLL
	static native int SetEnvironmentVariableW(int name, int value);

	static int ExpandEnvironmentStringsW;
	@SJC.WinDLL
	static native int ExpandEnvironmentStringsW(int text, int buffer, int length);

	static int LCMapStringW;
	@SJC.WinDLL
	static native int LCMapStringW(int locale, int flags, int text, int length, int buffer, int size);

	static int CompareStringOrdinal;
	@SJC.WinDLL
	static native int CompareStringOrdinal(int a, int na, int b, int nb, int ignoreCase);

	static int RegOpenKeyExW;
	@SJC.WinDLL
	static native int RegOpenKeyExW(int hive, int path, int options, int access, int result);

	static int RegQueryValueExW;
	@SJC.WinDLL
	static native int RegQueryValueExW(int key, int name, int reserved, int type, int data, int size);

	static int RegSetValueExW;
	@SJC.WinDLL
	static native int RegSetValueExW(int key, int name, int reserved, int type, int data, int size);

	static int RegDeleteValueW;
	@SJC.WinDLL
	static native int RegDeleteValueW(int key, int name);

	static int RegCloseKey;
	@SJC.WinDLL
	static native int RegCloseKey(int key);

	static int SendMessageTimeoutW;
	@SJC.WinDLL
	static native int SendMessageTimeoutW(int window, int message, int w, int l, int flags, int timeout, int result);

	static int WinHttpOpen;
	@SJC.WinDLL
	static native int WinHttpOpen(int agent, int proxy, int server, int bypass, int flags);

	static int WinHttpConnect;
	@SJC.WinDLL
	static native int WinHttpConnect(int session, int host, int port, int reserved);

	static int WinHttpOpenRequest;
	@SJC.WinDLL
	static native int WinHttpOpenRequest(int connection, int method, int path, int version, int referer, int accept, int flags);

	static int WinHttpSendRequest;
	@SJC.WinDLL
	static native int WinHttpSendRequest(int request, int headers, int length, int optional, int size, int total, int context);

	static int WinHttpReceiveResponse;
	@SJC.WinDLL
	static native int WinHttpReceiveResponse(int request, int reserved);

	static int WinHttpQueryHeaders;
	@SJC.WinDLL
	static native int WinHttpQueryHeaders(int request, int info, int name, int buffer, int length, int index);

	static int WinHttpReadData;
	@SJC.WinDLL
	static native int WinHttpReadData(int request, int buffer, int length, int count);

	static int WinHttpCloseHandle;
	@SJC.WinDLL
	static native int WinHttpCloseHandle(int handle);

	static int WinHttpSetTimeouts;
	@SJC.WinDLL
	static native int WinHttpSetTimeouts(int session, int resolve, int connect, int send, int receive);
}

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
	static native int LoadLibraryExW(int path, int file, int flags);

	static int GetProcAddress;
	static native int GetProcAddress(int module, int name);

	static int FreeLibrary;
	static native int FreeLibrary(int module);

	@Import("kernel32.dll")
	static native int GetModuleFileNameW(int module, int buffer, int size);

	@Import("kernel32.dll")
	static native int GetEnvironmentVariableW(int name, int buffer, int size);

	@Import("kernel32.dll")
	static native int GetStdHandle(int which);

	@Import("kernel32.dll")
	static native int WriteFile(int handle, int buffer, int length, int count, int overlapped);

	static int GetLastError;
	static native int GetLastError();

	@Import("kernel32.dll")
	static native int ReadFile(int handle, int buffer, int length, int count, int overlapped);

	@Import("kernel32.dll")
	static native int MoveFileExW(int oldPath, int newPath, int flags);

	@Import("kernel32.dll")
	static native int CreateFileW(int path, int access, int share, int security, int creation, int flags, int template);

	@Import("kernel32.dll")
	static native int CloseHandle(int handle);

	@Import("kernel32.dll")
	static native int CopyFileW(int source, int destination, int exclusive);

	@Import("kernel32.dll")
	static native int GetFileAttributesW(int path);

	@Import("kernel32.dll")
	static native int GetFinalPathNameByHandleW(int handle, int path, int length, int flags);

	@Import("kernel32.dll")
	static native int CreateMutexW(int security, int owner, int name);

	@Import("kernel32.dll")
	static native int WaitForSingleObject(int handle, int timeout);

	@Import("kernel32.dll")
	static native int GetExitCodeProcess(int process, int code);

	@Import("kernel32.dll")
	static native int ReleaseMutex(int handle);

	@Import("kernel32.dll")
	static native int SetFileInformationByHandle(int handle, int kind, int buffer, int size);

	@Import("kernel32.dll")
	static native int CreateProcessW(int program, int command, int security, int threadSecurity, int inherit, int flags, int environment, int directory, int startup, int info);

	@Import("kernel32.dll")
	static native int GetSystemDirectoryW(int path, int size);

	@Import("kernel32.dll")
	static native int SetEnvironmentVariableW(int name, int value);

	@Import("kernel32.dll")
	static native int ExpandEnvironmentStringsW(int text, int buffer, int length);

	@Import("kernel32.dll")
	static native int LCMapStringW(int locale, int flags, int text, int length, int buffer, int size);

	@Import("kernel32.dll")
	static native int CompareStringOrdinal(int a, int na, int b, int nb, int ignoreCase);

	@Import("advapi32.dll")
	static native int RegOpenKeyExW(int hive, int path, int options, int access, int result);

	@Import("advapi32.dll")
	static native int RegQueryValueExW(int key, int name, int reserved, int type, int data, int size);

	@Import("advapi32.dll")
	static native int RegSetValueExW(int key, int name, int reserved, int type, int data, int size);

	@Import("advapi32.dll")
	static native int RegDeleteValueW(int key, int name);

	@Import("advapi32.dll")
	static native int RegCloseKey(int key);

	@Import("user32.dll")
	static native int SendMessageTimeoutW(int window, int message, int w, int l, int flags, int timeout, int result);

	@Import("winhttp.dll")
	static native int WinHttpOpen(int agent, int proxy, int server, int bypass, int flags);

	@Import("winhttp.dll")
	static native int WinHttpConnect(int session, int host, int port, int reserved);

	@Import("winhttp.dll")
	static native int WinHttpOpenRequest(int connection, int method, int path, int version, int referer, int accept, int flags);

	@Import("winhttp.dll")
	static native int WinHttpSetOption(int request, int option, int buffer, int length);

	@Import("winhttp.dll")
	static native int WinHttpSendRequest(int request, int headers, int length, int optional, int size, int total, int context);

	@Import("winhttp.dll")
	static native int WinHttpReceiveResponse(int request, int reserved);

	@Import("winhttp.dll")
	static native int WinHttpQueryHeaders(int request, int info, int name, int buffer, int length, int index);

	@Import("winhttp.dll")
	static native int WinHttpReadData(int request, int buffer, int length, int count);

	@Import("winhttp.dll")
	static native int WinHttpCloseHandle(int handle);

	@Import("winhttp.dll")
	static native int WinHttpSetTimeouts(int session, int resolve, int connect, int send, int receive);
}

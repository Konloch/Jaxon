package rte;

import java.io.*;
import kernel.windows.Win64;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinFile extends FileHandle
{
	private static final int GENERIC_READ = 0x80000000;
	private static final int GENERIC_WRITE = 0x40000000;
	private static final int FILE_APPEND_DATA = 4;
	private static final int FILE_SHARE_READ_WRITE = 3;
	private static final int CREATE_NEW = 1;
	private static final int CREATE_ALWAYS = 2;
	private static final int OPEN_EXISTING = 3;
	private static final int OPEN_ALWAYS = 4;
	private static final int FILE_ATTRIBUTE_DIRECTORY = 0x10;
	private static final int FILE_ATTRIBUTE_NORMAL = 0x80;
	private static final int FILE_ATTRIBUTE_REPARSE_POINT = 0x400;
	private static final int FILE_FLAG_BACKUP_SEMANTICS = 0x02000000;
	private static final int FILE_FLAG_OPEN_REPARSE_POINT = 0x00200000;

	private static long CreateFileW;
	@SJC.WinDLL
	private static native int CreateFileW(long path, int access, int share, long security, int disposition, int flags, long template);

	private static long ReadFile;
	@SJC.WinDLL
	private static native int ReadFile(long handle, long buffer, int length, long count, long overlapped);

	private static long WriteFile;
	@SJC.WinDLL
	private static native int WriteFile(long handle, long buffer, int length, long count, long overlapped);

	private static long CloseHandle;
	@SJC.WinDLL
	private static native int CloseHandle(long handle);

	private static long SetFilePointerEx;
	@SJC.WinDLL
	private static native int SetFilePointerEx(long handle, long distance, long position, int origin);

	private static long GetFileSizeEx;
	@SJC.WinDLL
	private static native int GetFileSizeEx(long handle, long size);

	private static long GetFileAttributesW;
	@SJC.WinDLL
	private static native int GetFileAttributesW(long path);

	private static long GetFileAttributesExW;
	@SJC.WinDLL
	private static native int GetFileAttributesExW(long path, int level, long data);

	private static long GetFileInformationByHandle;
	@SJC.WinDLL
	private static native int GetFileInformationByHandle(long handle, long data);

	private static long GetFullPathNameW;
	@SJC.WinDLL
	private static native int GetFullPathNameW(long path, int capacity, long result, long filePart);

	private static long CreateDirectoryW;
	@SJC.WinDLL
	private static native int CreateDirectoryW(long path, long security);

	private static long DeleteFileW;
	@SJC.WinDLL
	private static native int DeleteFileW(long path);

	private static long RemoveDirectoryW;
	@SJC.WinDLL
	private static native int RemoveDirectoryW(long path);

	private static long MoveFileW;
	@SJC.WinDLL
	private static native int MoveFileW(long source, long dest);

	private static long FindFirstFileW;
	@SJC.WinDLL
	private static native long FindFirstFileW(long mask, long data);

	private static long FindNextFileW;
	@SJC.WinDLL
	private static native int FindNextFileW(long search, long data);

	private static long FindClose;
	@SJC.WinDLL
	private static native int FindClose(long search);

	private static long GetLastError;
	@SJC.WinDLL
	private static native int GetLastError();

	private final int[] count = new int[1];
	private final long[] value = new long[1];

	private WinFile(int handle)
	{
		super(handle);
	}

	private static void init()
	{
		long kernel = Win64.loadLibrary("kernel32.dll");
		CreateFileW = Win64.loadFunction(kernel, "CreateFileW");
		ReadFile = Win64.loadFunction(kernel, "ReadFile");
		WriteFile = Win64.loadFunction(kernel, "WriteFile");
		CloseHandle = Win64.loadFunction(kernel, "CloseHandle");
		SetFilePointerEx = Win64.loadFunction(kernel, "SetFilePointerEx");
		GetFileSizeEx = Win64.loadFunction(kernel, "GetFileSizeEx");
		GetFileAttributesW = Win64.loadFunction(kernel, "GetFileAttributesW");
		GetFileAttributesExW = Win64.loadFunction(kernel, "GetFileAttributesExW");
		GetFileInformationByHandle = Win64.loadFunction(kernel, "GetFileInformationByHandle");
		GetFullPathNameW = Win64.loadFunction(kernel, "GetFullPathNameW");
		CreateDirectoryW = Win64.loadFunction(kernel, "CreateDirectoryW");
		DeleteFileW = Win64.loadFunction(kernel, "DeleteFileW");
		RemoveDirectoryW = Win64.loadFunction(kernel, "RemoveDirectoryW");
		MoveFileW = Win64.loadFunction(kernel, "MoveFileW");
		FindFirstFileW = Win64.loadFunction(kernel, "FindFirstFileW");
		FindNextFileW = Win64.loadFunction(kernel, "FindNextFileW");
		FindClose = Win64.loadFunction(kernel, "FindClose");
		GetLastError = Win64.loadFunction(kernel, "GetLastError");
	}

	private static char[] path(String name)
	{
		if (name == null || name.length() == 0 || name.indexOf((char) 0) >= 0)
			return null;
		if (GetLastError == 0)
			init();
		char[] raw = new char[name.length() + 1];
		name.getChars(0, name.length(), raw, 0);
		if (name.startsWith("\\\\?\\") || name.startsWith("\\\\.\\"))
			return raw;
		int needed = GetFullPathNameW(MAGIC.addr(raw[0]), 0, 0, 0);
		if (needed == 0)
			return null;
		if (needed < 248)
			return raw;

		char[] absolute = new char[needed];
		int length = GetFullPathNameW(MAGIC.addr(raw[0]), needed, MAGIC.addr(absolute[0]), 0);
		if (length == 0 || length >= needed)
			return null;
		boolean unc = absolute[0] == '\\' && absolute[1] == '\\';
		String prefix = unc ? "\\\\?\\UNC\\" : "\\\\?\\";
		int start = unc ? 2 : 0;
		char[] extended = new char[prefix.length() + length - start + 1];
		prefix.getChars(0, prefix.length(), extended, 0);
		Arrays.copy(absolute, start, extended, prefix.length(), length - start);
		return extended;
	}

	private static int[] targetInfo(char[] file)
	{
		int fd = CreateFileW(MAGIC.addr(file[0]), 0, 7, 0, OPEN_EXISTING, FILE_FLAG_BACKUP_SEMANTICS, 0);
		if (fd == -1)
			return null;
		int[] data = new int[13];
		int ok = GetFileInformationByHandle(fd, MAGIC.addr(data[0]));
		CloseHandle(fd);
		return ok == 0 ? null : data;
	}

	public static int attributes(String name)
	{
		char[] file = path(name);
		int flags = file == null ? -1 : GetFileAttributesW(MAGIC.addr(file[0]));
		if (flags == -1 || (flags & FILE_ATTRIBUTE_REPARSE_POINT) == 0)
			return flags;
		int[] data = targetInfo(file);
		return data == null ? -1 : data[0];
	}

	public static boolean isDirectory(String name)
	{
		int flags = attributes(name);
		return flags != -1 && (flags & FILE_ATTRIBUTE_DIRECTORY) != 0;
	}

	public static boolean isFile(String name)
	{
		int flags = attributes(name);
		return flags != -1 && (flags & FILE_ATTRIBUTE_DIRECTORY) == 0;
	}

	public static long length(String name)
	{
		char[] file = path(name);
		int[] data = new int[9];
		if (file == null || GetFileAttributesExW(MAGIC.addr(file[0]), 0, MAGIC.addr(data[0])) == 0)
			return 0;
		if ((data[0] & FILE_ATTRIBUTE_REPARSE_POINT) != 0)
		{
			data = targetInfo(file);
			return data == null ? 0 : ((long) data[8] << 32) | (data[9] & 0xFFFFFFFFL);
		}
		return ((long) data[7] << 32) | (data[8] & 0xFFFFFFFFL);
	}

	public static boolean mkdir(String name)
	{
		char[] file = path(name);
		return file != null && CreateDirectoryW(MAGIC.addr(file[0]), 0) != 0;
	}

	public static boolean delete(String name)
	{
		char[] file = path(name);
		if (file == null)
			return false;
		long address = MAGIC.addr(file[0]);
		int flags = GetFileAttributesW(address);
		return flags != -1 && ((flags & FILE_ATTRIBUTE_DIRECTORY) != 0 ? RemoveDirectoryW(address) != 0 : DeleteFileW(address) != 0);
	}

	public static boolean delete(String name, boolean directory)
	{
		char[] file = path(name);
		if (file == null)
			return false;
		return directory ? RemoveDirectoryW(MAGIC.addr(file[0])) != 0 : DeleteFileW(MAGIC.addr(file[0])) != 0;
	}

	public static boolean rename(String from, String to)
	{
		char[] oldName = path(from);
		char[] newName = path(to);
		return oldName != null && newName != null && MoveFileW(MAGIC.addr(oldName[0]), MAGIC.addr(newName[0])) != 0;
	}

	public static String[] list(String name)
	{
		if (!isDirectory(name))
			return null;
		String mask = name.endsWith("\\") || name.endsWith("/") || name.endsWith(":") ? "*" : "\\*";
		char[] pattern = path(name + mask);
		if (pattern == null)
			return null;
		int[] data = new int[148];
		long address = MAGIC.addr(data[0]);
		long search = FindFirstFileW(MAGIC.addr(pattern[0]), address);
		if (search == -1)
			return GetLastError() == 2 ? new String[0] : null;
		try
		{
			FileNames names = new FileNames();
			do
			{
				int length = 0;
				while (length < 260 && MAGIC.rMem16(address + 44 + length * 2) != 0)
					length++;
				char[] chars = new char[length];
				for (int i = 0; i < length; i++)
					chars[i] = (char) MAGIC.rMem16(address + 44 + i * 2);
				names.add(new String(chars));
			} while (FindNextFileW(search, address) != 0);
			return GetLastError() == 18 ? names.toArray() : null;
		}
		finally
		{
			FindClose(search);
		}
	}

	public static boolean create(String name) throws IOException
	{
		char[] file = path(name);
		if (file == null)
			throw new IOException("Invalid file name");
		int fd = CreateFileW(MAGIC.addr(file[0]), GENERIC_WRITE, FILE_SHARE_READ_WRITE, 0, CREATE_NEW, FILE_ATTRIBUTE_NORMAL | FILE_FLAG_OPEN_REPARSE_POINT, 0);
		if (fd == -1)
		{
			int error = GetLastError();
			if (error == 80 || error == 183 || GetFileAttributesW(MAGIC.addr(file[0])) != -1)
				return false;
			throw new IOException("Could not create file");
		}
		if (CloseHandle(fd) == 0)
			throw new IOException("Could not close file");
		return true;
	}

	private static WinFile open(String name, int access, int disposition) throws IOException
	{
		char[] file = path(name);
		int fd = file == null ? -1 : CreateFileW(MAGIC.addr(file[0]), access, FILE_SHARE_READ_WRITE, 0, disposition, FILE_ATTRIBUTE_NORMAL, 0);
		if (fd == -1)
			throw new FileNotFoundException(name);
		return new WinFile(fd);
	}

	public static InputStream openInput(String name) throws IOException
	{
		return open(name, GENERIC_READ, OPEN_EXISTING).input();
	}

	private static WinFile openWriter(String name, int offset, boolean append) throws IOException
	{
		if (offset < 0)
			throw new IOException("Negative file offset");
		WinFile file = open(name, append ? FILE_APPEND_DATA : GENERIC_WRITE, append || offset != 0 ? OPEN_ALWAYS : CREATE_ALWAYS);
		if (!append && offset != 0)
			file.positionWriter(offset);
		return file;
	}

	public static OutputStream openOutput(String name, boolean append) throws IOException
	{
		return openWriter(name, 0, append).output();
	}

	public static void write(String name, int offset, InputStream stream, boolean append) throws IOException
	{
		if (stream == null)
			throw new NullPointerException("Stream is null");
		openWriter(name, offset, append).copyFrom(stream);
	}

	@Override
	int readBytes(byte[] buffer, int off, int len) throws IOException
	{
		if (ReadFile(handle, MAGIC.addr(buffer[off]), len, MAGIC.addr(count[0]), 0) == 0)
			throw new IOException("Could not read file");
		return count[0];
	}

	@Override
	int writeBytes(byte[] buffer, int off, int len) throws IOException
	{
		if (WriteFile(handle, MAGIC.addr(buffer[off]), len, MAGIC.addr(count[0]), 0) == 0)
			throw new IOException("Could not write file");
		return count[0];
	}

	@Override
	long seek(long offset, int origin) throws IOException
	{
		if (SetFilePointerEx(handle, offset, MAGIC.addr(value[0]), origin) == 0)
			throw new IOException("Could not seek file");
		return value[0];
	}

	@Override
	long size() throws IOException
	{
		if (GetFileSizeEx(handle, MAGIC.addr(value[0])) == 0)
			throw new IOException("Could not get file size");
		return value[0];
	}

	@Override
	void closeHandle(int handle) throws IOException
	{
		if (CloseHandle(handle) == 0)
			throw new IOException("Could not close file");
	}
}

package kernel.windows;

import java.io.*;
import java.nio.file.AtomicMoveNotSupportedException;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinServices implements Environment, ProcessEnvironment, FileSystem.Operations, WindowsServices
{
	private static final int ERROR_NOT_SAME_DEVICE = 17, ERROR_NOT_SUPPORTED = 50;

	public String lineSeparator()
	{
		return "\r\n";
	}

	public String userHome()
	{
		return getenv("USERPROFILE");
	}

	public String userName()
	{
		return getenv("USERNAME");
	}

	public String platform()
	{
		return "Windows";
	}

	public String architecture()
	{
		return Win32.ARCH;
	}

	public File executable()
	{
		char[] buffer = new char[32768];
		int length = WinBindings.getModuleFileNameW(0, MAGIC.addr(buffer[0]), buffer.length);
		if(length == 0 || length >= buffer.length)
			return null;

		return new File(new String(buffer, length));
	}

	public int processId()
	{
		return WinBindings.getCurrentProcessId();
	}

	public int run(File executable, String[] arguments) throws IOException
	{
		String path = executable.getPath();
		StringBuilder line = new StringBuilder();
		quote(line, path);

		for (String argument : arguments)
		{
			line.append(' ');
			quote(line, argument);
		}

		char[] program = wide(path), command = wide(line.toString());
		byte[] startup = new byte[MAGIC.ptrSize == 8 ? 104 : 68];
		long[] info = new long[3];
		startup[0] = (byte) startup.length;

		if (WinBindings.createProcessW(MAGIC.addr(program[0]), MAGIC.addr(command[0]), 0, 0, 1, 0, 0, 0, MAGIC.addr(startup[0]), MAGIC.addr(info[0])) == 0)
			throw new IOException("Could not start " + path);

		WinBindings.closeHandle(MAGIC.ptrSize == 8 ? info[1] : info[0] >>> 32);
		long process = MAGIC.ptrSize == 8 ? info[0] : (long) (int) info[0];

		try
		{
			int code = 0;
			if (WinBindings.waitForSingleObject(process, -1) != 0 || WinBindings.getExitCodeProcess(process, MAGIC.addr(code)) == 0)
				throw new IOException("Could not get exit code for " + path);

			return code;
		}
		finally
		{
			WinBindings.closeHandle(process);
		}
	}

	private static void quote(StringBuilder line, String value) throws IOException
	{
		line.append('"');

		int slashes = 0;
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if (c == 0)
				throw new IOException("Invalid character in command line");

			// Double backslashes before a quote, including the closing quote.
			if (c == '"')
				for (int j = 0; j <= slashes; j++)
					line.append('\\');

			line.append(c);
			slashes = c == '\\' ? slashes + 1 : 0;
		}

		for (int i = 0; i < slashes; i++)
			line.append('\\');

		line.append('"');
	}

	public String getenv(String name)
	{
		char[] key = wide(name);
		int capacity = WinBindings.getEnvironmentVariableW(MAGIC.addr(key[0]), 0, 0);
		if(capacity == 0)
			return null;

		char[] buffer = new char[capacity];
		int length = WinBindings.getEnvironmentVariableW(MAGIC.addr(key[0]), MAGIC.addr(buffer[0]), capacity);
		return length < capacity ? new String(buffer, length) : null;
	}

	public String realPath(File file) throws IOException
	{
		char[] path = wide(file.getPath());
		long handle = WinBindings.createFileW(MAGIC.addr(path[0]), 0, 7, 0, 3, 0x02000000, 0);
		if(handle == -1)
			throw new IOException("Cannot open " + file.getPath());

		try
		{
			char[] buffer = new char[32768];
			int n = WinBindings.getFinalPathNameByHandleW(handle, MAGIC.addr(buffer[0]), buffer.length, 0);
			if(n == 0 || n >= buffer.length)
				throw new IOException("Cannot resolve " + file.getPath());

			String result = new String(buffer, n);
			if(result.startsWith("\\\\?\\UNC\\"))
				return "\\\\" + result.substring(8);

			return result.startsWith("\\\\?\\") ? result.substring(4) : result;
		}
		finally
		{
			WinBindings.closeHandle(handle);
		}
	}

	public long lock(File file, boolean create) throws IOException
	{
		if (isLink(file))
			throw new IOException("Redirected path: " + file.getPath());

		char[] path = wide(file.getPath());
		// Exclusive access and FILE_FLAG_DELETE_ON_CLOSE keep the file for the lifetime of this handle.
		long handle = WinBindings.createFileW(MAGIC.addr(path[0]), 0x40010000, 0, 0, create ? 1 : 3, 0x04200080, 0);
		if (handle == -1)
			throw new IOException("Cannot lock " + file.getPath() + ". Check write access and other running processes.");

		return handle;
	}

	public void unlock(long handle)
	{
		WinBindings.closeHandle(handle);
	}

	public void copy(File source, File dest, boolean replace) throws IOException
	{
		char[] from = wide(source.getPath()), to = wide(dest.getPath());
		if(WinBindings.copyFileW(MAGIC.addr(from[0]), MAGIC.addr(to[0]), replace ? 0 : 1) == 0)
			throw new IOException("Could not copy " + source.getPath());
	}

	public boolean isLink(File file) throws IOException
	{
		char[] name = wide(file.getPath());
		int attributes = WinBindings.getFileAttributesW(MAGIC.addr(name[0]));
		return attributes != -1 && (attributes & 0x400) != 0;
	}

	public boolean canExecute(File file)
	{
		return file.isFile();
	}

	public boolean move(File source, File destination, boolean replace)
	{
		return rename(source, destination, replace) == 0;
	}

	public boolean atomicMove(File source, File destination, boolean replace) throws IOException
	{
		int error = rename(source, destination, replace);
		if (error == ERROR_NOT_SAME_DEVICE || error == ERROR_NOT_SUPPORTED)
			throw new AtomicMoveNotSupportedException(source.getPath(), destination.getPath(), "Atomic rename unavailable");

		return error == 0;
	}

	private int rename(File source, File destination, boolean replace)
	{
		char[] from = wide(source.getPath());
		char[] to = wide(destination.getPath());
		return WinBindings.moveFileExW(MAGIC.addr(from[0]), MAGIC.addr(to[0]), replace ? 9 : 8);
	}

	static char[] wide(String value)
	{
		char[] buf = new char[value.length() + 1];
		value.getChars(0, value.length(), buf, 0);
		return buf;
	}

	public boolean deleteOpenFile(File file)
	{
		char[] path = WinServices.wide(file.getPath());
		long handle = WinBindings.createFileW(MAGIC.addr(path[0]), 0x10000, 7, 0, 3, 0x00200080, 0);
		if(handle == -1)
			return false;

		int[] flags = new int[1];
		flags[0] = 3;
		int result = WinBindings.setFileInformationByHandle(handle, 21, MAGIC.addr(flags[0]), 4);
		WinBindings.closeHandle(handle);
		return result != 0;
	}

	public String systemDirectory()
	{
		char[] system = new char[32768];
		int n = WinBindings.getSystemDirectoryW(MAGIC.addr(system[0]), system.length);
		return n == 0 || n >= system.length ? null : new String(system, n);
	}

	public boolean startHidden(String executable, String commandLine, String name, String value)
	{
		char[] program = wide(executable), command = wide(commandLine);
		String original = getenv(name);
		char[] previous = original == null ? null : wide(original);
		char[] variable = wide(name), data = wide(value);
		byte[] startup = new byte[MAGIC.ptrSize == 8 ? 104 : 68];
		long[] info = new long[3];
		startup[0] = (byte) startup.length;

		if (WinBindings.setEnvironmentVariableW(MAGIC.addr(variable[0]), MAGIC.addr(data[0])) == 0)
			return false;

		try
		{
			if (WinBindings.createProcessW(MAGIC.addr(program[0]), MAGIC.addr(command[0]), 0, 0, 0, 0x08000000, 0, 0, MAGIC.addr(startup[0]), MAGIC.addr(info[0])) == 0)
				return false;

			WinBindings.closeHandle(MAGIC.ptrSize == 8 ? info[0] : (long) (int) info[0]);
			WinBindings.closeHandle(MAGIC.ptrSize == 8 ? info[1] : info[0] >>> 32);
			return true;
		}
		finally
		{
			WinBindings.setEnvironmentVariableW(MAGIC.addr(variable[0]), previous == null ? 0 : MAGIC.addr(previous[0]));
		}
	}

	public long acquireMutex(String name, int timeout) throws IOException
	{
		if (name == null)
			throw new NullPointerException("Lock name is null");

		char[] key = wide("Local\\" + name);
		long mutex = WinBindings.createMutexW(0, 0, MAGIC.addr(key[0]));
		if (mutex == 0)
			throw new IOException("Could not create mutex");

		int status = WinBindings.waitForSingleObject(mutex, timeout);
		if (status != 0 && status != 128)
		{
			WinBindings.closeHandle(mutex);
			throw new IOException("Could not acquire mutex");
		}

		return mutex;
	}

	public void releaseMutex(long handle)
	{
		WinBindings.releaseMutex(handle);
		WinBindings.closeHandle(handle);
	}

	public String searchPath(boolean machine) throws IOException
	{
		return WinPath.read(machine);
	}

	public void setSearchPath(boolean machine, String expected, String value) throws IOException
	{
		WinPath.write(machine, expected, value);
	}

	public boolean matchesDirectory(String entry, String directory)
	{
		return WinPath.matches(entry, directory);
	}

	public void notifyEnvironmentChanged()
	{
		char[] env = wide("Environment");
		long[] result = new long[1];
		WinBindings.sendMessageTimeoutW(65535, 26, 0, MAGIC.addr(env[0]), 2, 200, MAGIC.addr(result[0]));
	}
}

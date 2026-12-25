package rte;

import java.io.*;
import java.nio.file.AtomicMoveNotSupportedException;
import kernel.macos.Darwin;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class MacServices extends UnixServices
{
	private static final int O_RDWR = 2, O_NONBLOCK = 4, O_NOFOLLOW = 0x100, O_CREAT = 0x200, O_DIRECTORY = 0x100000;
	private static final int LOCK_EX = 2, LOCK_NB = 4, RENAME_EXCL = 4;
	private static final int EXDEV = 18, ENOTSUP = 45, ENOSYS = 78, EOPNOTSUPP = 102;

	public String platform()
	{
		return "macOS";
	}

	public String architecture()
	{
		return Darwin.ARCH;
	}

	public int run(File executable, String[] arguments) throws IOException
	{
		NativeLibrary library = NativeLibrary.load("/usr/lib/libSystem.B.dylib");

		try
		{
			NativeFunction wait = library.function("waitpid");
			long environment = MAGIC.rMem64(library.function("_NSGetEnviron").call());
			int pid = spawn(library, executable, arguments, environment);

			int status = 0, result;
			do
			{
				result = (int) wait.call(pid, MAGIC.addr(status), 0);
			} while (result == -1 && Darwin.errno() == 4);

			if (result != pid)
				throw new IOException("Could not wait for " + executable.getPath());

			return exitCode(status);
		}
		finally
		{
			library.close();
		}
	}

	private static String string(long address)
	{
		int length = 0;
		while (MAGIC.rMem8(address + length) != 0)
			length++;

		return MacPath.string(address, length);
	}

	public File executable()
	{
		byte[] path = new byte[1024];
		int[] size = new int[1];
		size[0] = path.length;

		if ((int) Darwin.call(Darwin.GET_EXECUTABLE_PATH, MAGIC.addr(path[0]), MAGIC.addr(size[0]), 0) != 0)
		{
			if (size[0] <= path.length)
				return null;

			path = new byte[size[0]];
			if ((int) Darwin.call(Darwin.GET_EXECUTABLE_PATH, MAGIC.addr(path[0]), MAGIC.addr(size[0]), 0) != 0)
				return null;
		}

		return new File(string(MAGIC.addr(path[0])));
	}

	public int processId()
	{
		return (int) Darwin.call(Darwin.GETPID, 0, 0, 0);
	}

	public String getenv(String name)
	{
		byte[] key = MacPath.bytes(name);
		if (key == null)
			return null;

		long value = Darwin.call(Darwin.GETENV, MAGIC.addr(key[0]), 0, 0);
		return value == 0 ? null : string(value);
	}

	public String realPath(File file) throws IOException
	{
		byte[] path = MacPath.bytes(file.getPath()), resolved = new byte[1024];
		if (path == null || Darwin.call(Darwin.REALPATH, MAGIC.addr(path[0]), MAGIC.addr(resolved[0]), 0) == 0)
			throw new IOException("Cannot resolve " + file.getPath());

		return string(MAGIC.addr(resolved[0]));
	}

	public boolean isLink(File file) throws IOException
	{
		byte[] path = MacPath.bytes(file.getPath()), stat = new byte[144];
		if (path == null)
			throw new IOException("Invalid file name");

		if ((int) Darwin.call(Darwin.LSTAT, MAGIC.addr(path[0]), MAGIC.addr(stat[0]), 0) == 0)
			return (MAGIC.rMem16(MAGIC.addr(stat[4])) & 0170000) == 0120000;

		int error = Darwin.errno();
		if (error == 2 || error == 20)
			return false;

		throw new IOException("Cannot inspect " + file.getPath());
	}

	public boolean canExecute(File file)
	{
		byte[] path = MacPath.bytes(file.getPath());
		return path != null && (int) Darwin.call(Darwin.ACCESS, MAGIC.addr(path[0]), 1, 0) == 0;
	}

	public boolean create(File file, int mode) throws IOException
	{
		return MacFile.create(file.getPath(), mode);
	}

	public int mode(File file) throws IOException
	{
		byte[] stat = MacFile.stat(file.getPath());
		if (stat == null)
			throw new IOException("Cannot read permissions on " + file.getPath());

		return MAGIC.rMem16(MAGIC.addr(stat[4])) & 07777;
	}

	public void setMode(File file, int mode) throws IOException
	{
		byte[] path = MacPath.bytes(file.getPath());
		if (path == null || (int) Darwin.call(Darwin.CHMOD, MAGIC.addr(path[0]), mode, 0) != 0)
			throw new IOException("Cannot set permissions on " + file.getPath());
	}

	public boolean move(File source, File destination, boolean replace)
	{
		return rename(source, destination, replace) == 0;
	}

	public boolean atomicMove(File source, File destination, boolean replace) throws IOException
	{
		int error = rename(source, destination, replace);
		if (error == EXDEV || error == ENOTSUP || error == ENOSYS || error == EOPNOTSUPP)
			throw new AtomicMoveNotSupportedException(source.getPath(), destination.getPath(), "Atomic rename unavailable");

		return error == 0;
	}

	private int rename(File source, File destination, boolean replace)
	{
		byte[] from = MacPath.bytes(source.getPath()), to = MacPath.bytes(destination.getPath());
		if (from == null || to == null)
			return -1;

		if ((int) Darwin.call(replace ? Darwin.RENAME : Darwin.RENAMEX_NP, MAGIC.addr(from[0]), MAGIC.addr(to[0]), replace ? 0 : RENAME_EXCL) == 0)
			return 0;

		return Darwin.errno();
	}

	boolean sameFile(long handle, File file)
	{
		byte[] path = MacPath.bytes(file.getPath()), stat = new byte[144], open = new byte[144];
		if (path == null || (int) Darwin.call(Darwin.LSTAT, MAGIC.addr(path[0]), MAGIC.addr(stat[0]), 0) != 0 ||
				(int) Darwin.call(Darwin.FSTAT, handle, MAGIC.addr(open[0]), 0) != 0)
			return false;

		return (MAGIC.rMem16(MAGIC.addr(open[4])) & 0170000) == 0100000 && MAGIC.rMem64(MAGIC.addr(open[96])) == 0 &&
				MAGIC.rMem32(MAGIC.addr(open[0])) == MAGIC.rMem32(MAGIC.addr(stat[0])) &&
				MAGIC.rMem64(MAGIC.addr(open[8])) == MAGIC.rMem64(MAGIC.addr(stat[8]));
	}

	long lockFile(File file, boolean create) throws IOException
	{
		int fd = MacFile.open(file.getPath(), O_RDWR | O_NONBLOCK | O_NOFOLLOW | (create ? O_CREAT : 0));
		if (fd >= 0)
		{
			if ((int) Darwin.call(Darwin.FLOCK, fd, LOCK_EX | LOCK_NB, 0) == 0 && sameFile(fd, file))
				return (long) fd;

			closeLock(fd);
		}

		throw new IOException("Cannot lock " + file.getPath());
	}

	long lockDirectory(File directory, int timeout) throws IOException
	{
		int fd = MacFile.open(directory.getPath(), O_DIRECTORY | O_NOFOLLOW);
		if (fd >= 0)
		{
			long end = System.currentTimeMillis() + timeout;
			for (;;)
			{
				if ((int) Darwin.call(Darwin.FLOCK, fd, LOCK_EX | LOCK_NB, 0) == 0)
					return (long) fd;

				int error = Darwin.errno();
				if ((error != 35 && error != 4) || System.currentTimeMillis() >= end)
					break;

				Darwin.call(Darwin.USLEEP, 10000, 0, 0);
			}

			closeLock(fd);
		}

		throw new IOException("Cannot lock " + directory.getPath());
	}

	void closeLock(long handle)
	{
		Darwin.call(Darwin.CLOSE, handle, 0, 0);
	}
}

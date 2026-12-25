package rte;

import java.io.*;
import java.nio.file.AtomicMoveNotSupportedException;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class LinServices extends UnixServices
{
	private static final int O_CREAT = 0x200, O_NONBLOCK = 4, O_DIRECTORY = 0x20000, O_NOFOLLOW = 0x100;
	private static final int LOCK_EX = 2, LOCK_NB = 4, EWOULDBLOCK = 35, EXDEV = 18, LINK = 9;
	private static final int CTL_KERN = 1, KERN_PROC = 14, KERN_PROC_PATHNAME = 12;

	public String platform()
	{
		return "FreeBSD";
	}

	public String architecture()
	{
		return LinNative.ARCH;
	}

	public int run(File executable, String[] arguments) throws IOException
	{
		NativeLibrary library = NativeLibrary.load("libc.so.7");

		try
		{
			int pid = spawn(library, executable, arguments, LinNative.environment());

			int status = 0, result;
			do
			{
				result = LinNative.syscall(LinNative.WAIT4, pid, MAGIC.addr(status), 0, 0, 0);
			} while (result == -4);

			if (result != pid)
				throw new IOException("Could not wait for " + executable.getPath());

			return exitCode(status);
		}
		finally
		{
			library.close();
		}
	}

	public String getenv(String name)
	{
		byte[] key = LinuxPath.bytes(name);
		if (key == null)
			return null;

		// The environment follows argc, argv and the null pointer after argv.
		long entry;
		int env = (int) LinNative.stack(0) + 2;
		while ((entry = LinNative.stack(env++)) != 0)
		{
			int i = 0;
			while (key[i] != 0 && key[i] == LinNative.readByte(entry + i))
				i++;

			if (key[i] == 0 && LinNative.readByte(entry + i) == '=')
				return LinuxPath.string(entry + i + 1);
		}

		return null;
	}

	public File executable()
	{
		int[] mib = {CTL_KERN, KERN_PROC, KERN_PROC_PATHNAME, -1};
		byte[] data = new byte[4096];
		long size = data.length;

		if (LinNative.syscall(LinNative.SYSCTL, MAGIC.addr(mib[0]), 4, MAGIC.addr(data[0]), MAGIC.addr(size), 0) < 0 || size <= 1)
			return null;

		return new File(LinuxPath.string(MAGIC.addr(data[0])));
	}

	public int processId()
	{
		return LinNative.call(LinNative.GETPID, 0, 0, 0);
	}

	public String realPath(File file) throws IOException
	{
		byte[] path = LinuxPath.bytes(file.getPath());
		byte[] data = new byte[4096];

		if (path == null || LinNative.syscall(LinNative.REALPATHAT, LinNative.AT_FDCWD, MAGIC.addr(path[0]), MAGIC.addr(data[0]), data.length, 0) < 0)
			throw new IOException("Cannot resolve " + file.getPath());

		return LinuxPath.string(MAGIC.addr(data[0]));
	}

	public boolean isLink(File file) throws IOException
	{
		byte[] data = new byte[LinNative.STAT_BYTES];
		int status = LinNative.stat(file.getPath(), data, LinNative.AT_SYMLINK_NOFOLLOW);

		if (status == -2 || status == -20)
			return false;

		if (status < 0)
			throw new IOException("Cannot inspect " + file.getPath());

		return (MAGIC.rMem32(MAGIC.addr(data[LinNative.ST_MODE])) & 0170000) == 0120000;
	}

	public boolean canExecute(File file)
	{
		byte[] path = LinuxPath.bytes(file.getPath());
		return path != null && LinNative.call(LinNative.ACCESS, MAGIC.addr(path[0]), 1, 0) == 0;
	}

	public boolean create(File file, int mode) throws IOException
	{
		return LinFile.create(file.getPath(), mode);
	}

	public int mode(File file) throws IOException
	{
		byte[] data = new byte[LinNative.STAT_BYTES];
		if (LinNative.stat(file.getPath(), data, 0) < 0)
			throw new IOException("Cannot inspect " + file.getPath());

		return MAGIC.rMem32(MAGIC.addr(data[LinNative.ST_MODE])) & 07777;
	}

	public void setMode(File file, int mode) throws IOException
	{
		byte[] path = LinuxPath.bytes(file.getPath());
		if (path == null || LinNative.call(LinNative.CHMOD, MAGIC.addr(path[0]), mode, 0) < 0)
			throw new IOException("Cannot change permissions on " + file.getPath());
	}

	public boolean move(File source, File destination, boolean replace)
	{
		return rename(source, destination, replace) == 0;
	}

	public boolean atomicMove(File source, File destination, boolean replace) throws IOException
	{
		if (!replace)
			throw new AtomicMoveNotSupportedException(source.getPath(), destination.getPath(), "Atomic rename without replacement unavailable");

		int result = rename(source, destination, true);
		if (result == -EXDEV)
			throw new AtomicMoveNotSupportedException(source.getPath(), destination.getPath(), "Atomic rename unavailable");

		return result == 0;
	}

	private int rename(File source, File destination, boolean replace)
	{
		byte[] from = LinuxPath.bytes(source.getPath()), to = LinuxPath.bytes(destination.getPath());
		if (from == null || to == null)
			return -1;

		if (replace)
			return LinNative.call(LinNative.RENAME, MAGIC.addr(from[0]), MAGIC.addr(to[0]), 0);

		//Link first so a concurrent creator can never be overwritten.
		int result = LinNative.call(LINK, MAGIC.addr(from[0]), MAGIC.addr(to[0]), 0);
		if (result < 0)
			return result;

		return LinNative.call(LinNative.UNLINK, MAGIC.addr(from[0]), 0, 0);
	}

	boolean sameFile(long fd, File file)
	{
		byte[] name = new byte[LinNative.STAT_BYTES], handle = new byte[LinNative.STAT_BYTES];

		if (LinNative.stat(file.getPath(), name, LinNative.AT_SYMLINK_NOFOLLOW) < 0 || LinNative.call(LinNative.FSTAT, (int) fd, MAGIC.addr(handle[0]), 0) < 0)
			return false;

		return (MAGIC.rMem32(MAGIC.addr(handle[LinNative.ST_MODE])) & 0170000) == 0100000 &&
				MAGIC.rMem64(MAGIC.addr(handle[LinNative.ST_SIZE])) == 0 &&
				MAGIC.rMem64(MAGIC.addr(handle[0])) == MAGIC.rMem64(MAGIC.addr(name[0])) &&
				MAGIC.rMem64(MAGIC.addr(handle[LinNative.ST_INO])) == MAGIC.rMem64(MAGIC.addr(name[LinNative.ST_INO]));
	}

	long lockFile(File file, boolean create) throws IOException
	{
		int fd = LinFile.open(file.getPath(), 1 | O_NONBLOCK | O_NOFOLLOW | (create ? O_CREAT : 0));

		if (fd >= 0)
		{
			if (LinNative.call(LinNative.FLOCK, fd, LOCK_EX | LOCK_NB, 0) == 0 && sameFile(fd, file))
				return (long) fd;

			closeLock(fd);
		}

		throw new IOException("Cannot lock " + file.getPath());
	}

	long lockDirectory(File directory, int timeout) throws IOException
	{
		int fd = LinFile.open(directory.getPath(), O_DIRECTORY);

		if (fd >= 0)
		{
			int status;
			while ((status = LinNative.call(LinNative.FLOCK, fd, LOCK_EX | LOCK_NB, 0)) == -EWOULDBLOCK && timeout > 0)
			{
				int delay = timeout < 50 ? timeout : 50;
				LinNative.call(LinNative.POLL, 0, 0, delay);
				timeout -= delay;
			}

			if (status == 0)
				return (long) fd;

			closeLock(fd);
		}

		throw new IOException("Cannot lock " + directory.getPath());
	}

	void closeLock(long handle)
	{
		LinNative.call(LinNative.CLOSE, (int) handle, 0, 0);
	}
}

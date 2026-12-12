package rte;

import java.io.*;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class LinFile extends FileHandle
{
	private static final int O_WRONLY = 1, O_CREAT = 64, O_EXCL = 128, O_TRUNC = 512, O_APPEND = 1024;
	private static final int O_DIRECTORY = 0x10000, O_CLOEXEC = 0x80000;
	private static final int S_IFMT = 0170000, S_IFDIR = 0040000, S_IFREG = 0100000;

	private final byte[] stat = new byte[LinNative.STAT_BYTES];

	LinFile(int handle)
	{
		super(handle);
	}

	public static String[] arguments()
	{
		int argc = (int) LinNative.stack(0);
		String[] args = new String[argc > 0 ? argc - 1 : 0];
		for (int i = 0; i < args.length; i++)
			args[i] = LinuxPath.string(LinNative.stack(i + 2));

		return args;
	}

	public static void print(int c)
	{
		LinNative.call(LinNative.WRITE, 1, MAGIC.addr(c), 1);
	}

	private static byte[] stat(String name)
	{
		byte[] path = LinuxPath.bytes(name);
		byte[] data = new byte[LinNative.STAT_BYTES];

		if (path == null || LinNative.call(LinNative.STAT, MAGIC.addr(path[0]), MAGIC.addr(data[0]), 0) < 0)
			return null;

		return data;
	}

	public static boolean exists(String name)
	{
		return stat(name) != null;
	}

	public static boolean isDirectory(String name)
	{
		byte[] data = stat(name);
		return data != null && (MAGIC.rMem32(MAGIC.addr(data[LinNative.ST_MODE])) & S_IFMT) == S_IFDIR;
	}

	public static boolean isFile(String name)
	{
		byte[] data = stat(name);
		return data != null && (MAGIC.rMem32(MAGIC.addr(data[LinNative.ST_MODE])) & S_IFMT) == S_IFREG;
	}

	public static long length(String name)
	{
		byte[] data = stat(name);
		return data == null ? 0 : MAGIC.rMem64(MAGIC.addr(data[LinNative.ST_SIZE]));
	}

	public static boolean mkdir(String name)
	{
		byte[] path = LinuxPath.bytes(name);
		return path != null && LinNative.call(LinNative.MKDIR, MAGIC.addr(path[0]), 0777, 0) == 0;
	}

	public static boolean delete(String name)
	{
		byte[] path = LinuxPath.bytes(name);
		if (path == null)
			return false;

		int result = LinNative.call(LinNative.UNLINK, MAGIC.addr(path[0]), 0, 0);
		return result == 0 || ((result == -21 || result == -1) && LinNative.call(LinNative.RMDIR, MAGIC.addr(path[0]), 0, 0) == 0);
	}

	public static boolean rename(String from, String to)
	{
		byte[] a = LinuxPath.bytes(from);
		byte[] b = LinuxPath.bytes(to);
		return a != null && b != null && LinNative.call(LinNative.RENAME, MAGIC.addr(a[0]), MAGIC.addr(b[0]), 0) == 0;
	}

	static int open(String name, int flags)
	{
		return open(name, flags, 0666);
	}

	private static int open(String name, int flags, int mode)
	{
		byte[] path = LinuxPath.bytes(name);
		return path == null ? -22 : LinNative.call(LinNative.OPEN, MAGIC.addr(path[0]), flags | LinNative.O_LARGEFILE | O_CLOEXEC, mode);
	}

	public static String[] list(String name)
	{
		int fd = open(name, O_DIRECTORY);
		if (fd < 0)
			return null;

		try
		{
			FileNames names = new FileNames();
			byte[] data = new byte[8192];

			int count;
			while ((count = LinNative.call(LinNative.GETDENTS64, fd, MAGIC.addr(data[0]), data.length)) > 0)
			{
				for (int i = 0; i < count; )
				{
					if (count - i < 20)
						return null;

					int length = MAGIC.rMem16(MAGIC.addr(data[i + 16])) & 65535;
					if (length < 20 || length > count - i)
						return null;

					int end = 19;
					while (end < length && data[i + end] != 0)
						end++;

					if (end == length)
						return null;

					names.add(LinuxPath.string(MAGIC.addr(data[i + 19]), end - 19));
					i += length;
				}
			}

			return count == 0 ? names.toArray() : null;
		}
		finally
		{
			LinNative.call(LinNative.CLOSE, fd, 0, 0);
		}
	}

	public static boolean create(String name) throws IOException
	{
		return create(name, 0666);
	}

	static boolean create(String name, int mode) throws IOException
	{
		int fd = open(name, O_WRONLY | O_CREAT | O_EXCL, mode);

		if (fd == -17)
			return false;

		if (fd < 0)
			throw new IOException("Could not create file");

		if (LinNative.call(LinNative.CLOSE, fd, 0, 0) < 0)
			throw new IOException("Could not close file");

		return true;
	}

	public static InputStream openInput(String name) throws IOException
	{
		int fd = open(name, 0);
		if (fd < 0)
			throw new FileNotFoundException(name);

		LinFile file = new LinFile(fd);

		if (LinNative.call(LinNative.FSTAT, fd, MAGIC.addr(file.stat[0]), 0) < 0 ||
				(MAGIC.rMem32(MAGIC.addr(file.stat[LinNative.ST_MODE])) & S_IFMT) == S_IFDIR)
		{
			file.close();
			throw new FileNotFoundException(name);
		}

		return file.input();
	}

	private static LinFile openWriter(String name, int offset, boolean append) throws IOException
	{
		if (offset < 0)
			throw new IOException("Negative file offset");
		int flags = O_WRONLY | O_CREAT;
		if (append)
			flags |= O_APPEND;
		else if (offset == 0)
			flags |= O_TRUNC;
		int fd = open(name, flags);
		if (fd < 0)
			throw new FileNotFoundException(name);
		LinFile file = new LinFile(fd);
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
		int count = LinNative.call(LinNative.READ, handle, MAGIC.addr(buffer[off]), len);
		if (count < 0)
			throw new IOException("Could not read file");

		return count;
	}

	@Override
	int writeBytes(byte[] buffer, int off, int len) throws IOException
	{
		int count = LinNative.call(LinNative.WRITE, handle, MAGIC.addr(buffer[off]), len);
		if (count < 0)
			throw new IOException("Could not write file");

		return count;
	}

	@Override
	long seek(long offset, int origin) throws IOException
	{
		long position = LinNative.seek(handle, offset, origin);
		if (position < 0)
			throw new IOException("Could not seek file");

		return position;
	}

	@Override
	long size() throws IOException
	{
		if (LinNative.call(LinNative.FSTAT, handle, MAGIC.addr(stat[0]), 0) < 0)
			throw new IOException("Could not get file size");

		return MAGIC.rMem64(MAGIC.addr(stat[LinNative.ST_SIZE]));
	}

	@Override
	void closeHandle(int handle) throws IOException
	{
		if (LinNative.call(LinNative.CLOSE, handle, 0, 0) < 0)
			throw new IOException("Could not close file");
	}
}

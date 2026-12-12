package rte;

import java.io.*;
import kernel.macos.Darwin;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class MacFile extends FileHandle
{
	private static final int O_WRONLY = 1, O_APPEND = 8, O_CREAT = 0x200, O_TRUNC = 0x400;
	private static final int O_EXCL = 0x800, O_CLOEXEC = 0x1000000;
	private static final int S_IFMT = 0170000, S_IFDIR = 0040000, S_IFREG = 0100000;
	private final byte[] stat = new byte[144];

	MacFile(int handle)
	{
		super(handle);
	}

	public static String[] arguments()
	{
		int count = (int) Darwin.slot(0);
		long argv = Darwin.slot(1);
		String[] args = new String[count > 0 ? count - 1 : 0];

		for(int i = 0; i < args.length; i++)
		{
			long address = MAGIC.rMem64(argv + (i + 1L) * 8);
			int length = 0;
			while (MAGIC.rMem8(address + length) != 0)
				length++;
			args[i] = MacPath.string(address, length);
		}
		return args;
	}

	static byte[] stat(String name)
	{
		byte[] path = MacPath.bytes(name);
		byte[] data = new byte[144];

		if(path == null || (int) Darwin.call(Darwin.STAT, MAGIC.addr(path[0]), MAGIC.addr(data[0]), 0) < 0)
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
		return data != null && (MAGIC.rMem16(MAGIC.addr(data[4])) & S_IFMT) == S_IFDIR;
	}

	public static boolean isFile(String name)
	{
		byte[] data = stat(name);
		return data != null && (MAGIC.rMem16(MAGIC.addr(data[4])) & S_IFMT) == S_IFREG;
	}

	public static long length(String name)
	{
		byte[] data = stat(name);
		return data == null ? 0 : MAGIC.rMem64(MAGIC.addr(data[96]));
	}

	public static boolean mkdir(String name)
	{
		byte[] path = MacPath.bytes(name);
		return path != null && (int) Darwin.call(Darwin.MKDIR, MAGIC.addr(path[0]), 0777, 0) == 0;
	}

	public static boolean delete(String name)
	{
		byte[] path = MacPath.bytes(name);
		return path != null && (int) Darwin.call(Darwin.REMOVE, MAGIC.addr(path[0]), 0, 0) == 0;
	}

	public static boolean rename(String from, String to)
	{
		byte[] a = MacPath.bytes(from), b = MacPath.bytes(to);
		return a != null && b != null && (int) Darwin.call(Darwin.RENAME, MAGIC.addr(a[0]), MAGIC.addr(b[0]), 0) == 0;
	}

	static int open(String name, int flags)
	{
		return open(name, flags, 0666);
	}

	private static int open(String name, int flags, int mode)
	{
		byte[] path = MacPath.bytes(name);
		if (path == null)
			return -22;

		int fd;
		do
		{
			fd = (int) Darwin.call(Darwin.OPEN, MAGIC.addr(path[0]), flags | O_CLOEXEC, mode);
			if(fd < 0)
				fd = -Darwin.errno();
		} while(fd == -4);

		return fd;
	}

	public static String[] list(String name)
	{
		byte[] path = MacPath.bytes(name);
		if (path == null)
			return null;

		long dir = Darwin.call(Darwin.OPENDIR, MAGIC.addr(path[0]), 0, 0);
		if(dir == 0)
			return null;
		try
		{
			FileNames names = new FileNames();
			long error = Darwin.call(Darwin.ERROR, 0, 0, 0);

			for(;;)
			{
				MAGIC.wMem32(error, 0);
				long entry = Darwin.call(Darwin.READDIR, dir, 0, 0);
				if(entry == 0)
					return MAGIC.rMem32(error) == 0 ? names.toArray() : null;

				int length = MAGIC.rMem16(entry + 18) & 65535;
				if(length >= 1024 || length + 22 > (MAGIC.rMem16(entry + 16) & 65535))
					return null;

				names.add(MacPath.string(entry + 21, length));
			}
		}
		finally
		{
			Darwin.call(Darwin.CLOSEDIR, dir, 0, 0);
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

		if((int) Darwin.call(Darwin.CLOSE, fd, 0, 0) < 0)
			throw new IOException("Could not close file");
		return true;
	}

	public static InputStream openInput(String name) throws IOException
	{
		int fd = open(name, 0);
		if (fd < 0)
			throw new FileNotFoundException(name);
		MacFile file = new MacFile(fd);
		if((int) Darwin.call(Darwin.FSTAT, fd, MAGIC.addr(file.stat[0]), 0) < 0
				|| (MAGIC.rMem16(MAGIC.addr(file.stat[4])) & S_IFMT) == S_IFDIR)
		{
			file.close();
			throw new FileNotFoundException(name);
		}
		return file.input();
	}

	private static MacFile openWriter(String name, int offset, boolean append) throws IOException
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
		MacFile file = new MacFile(fd);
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

	private int transfer(int operation, byte[] buffer, int off, int len) throws IOException
	{
		int count;

		do
		{
			count = (int) Darwin.call(operation, handle, MAGIC.addr(buffer[off]), len);
		} while(count < 0 && Darwin.errno() == 4);

		if(count < 0)
			throw new IOException("File transfer failed");

		return count;
	}

	@Override
	int readBytes(byte[] buffer, int off, int len) throws IOException
	{
		return transfer(Darwin.READ, buffer, off, len);
	}

	@Override
	int writeBytes(byte[] buffer, int off, int len) throws IOException
	{
		return transfer(Darwin.WRITE, buffer, off, len);
	}

	@Override
	long seek(long offset, int origin) throws IOException
	{
		long result = Darwin.call(Darwin.LSEEK, handle, offset, origin);
		if(result < 0)
			throw new IOException("Could not seek file");

		return result;
	}

	@Override
	long size() throws IOException
	{
		if((int) Darwin.call(Darwin.FSTAT, handle, MAGIC.addr(stat[0]), 0) < 0)
			throw new IOException("Could not get file size");

		return MAGIC.rMem64(MAGIC.addr(stat[96]));
	}

	@Override
	void closeHandle(int handle) throws IOException
	{
		if((int) Darwin.call(Darwin.CLOSE, handle, 0, 0) < 0)
			throw new IOException("Could not close file");
	}
}

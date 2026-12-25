package rte;

import kernel.linux.Linux;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class LinNative
{
	static final String ARCH = "amd64";
	static final int READ = 0, WRITE = 1, OPEN = 2, CLOSE = 3, STAT = 4, FSTAT = 5, LSTAT = 6, POLL = 7;
	static final int ACCESS = 21, GETPID = 39, FLOCK = 73, RENAME = 82, MKDIR = 83, RMDIR = 84;
	static final int UNLINK = 87, READLINK = 89, CHMOD = 90, GETDENTS64 = 217, RENAMEAT2 = 316;
	static final int O_LARGEFILE = 0;
	static final int WAIT4 = 61;
	private static final int LSEEK = 8;

	static final int STAT_BYTES = 144, ST_INO = 8, ST_MODE = 24, ST_SIZE = 48;

	static long stack(int index)
	{
		return MAGIC.rMem64(Linux.stack() + index * 8L);
	}

	static long environment()
	{
		return Linux.stack() + (stack(0) + 2) * 8;
	}

	static byte readByte(long address)
	{
		return MAGIC.rMem8(address);
	}

	static int syscall(int number, long a, long b, long c, long d, long e)
	{
		return (int) Linux.syscall(number, a, b, c, d, e, 0);
	}

	static int call(int number, long a, long b, long c)
	{
		return (int) Linux.call(number, a, b, c);
	}

	static long seek(int handle, long offset, int origin)
	{
		return Linux.call(LSEEK, handle, offset, origin);
	}
}

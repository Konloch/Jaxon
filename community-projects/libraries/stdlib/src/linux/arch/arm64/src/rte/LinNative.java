package rte;

import kernel.linux.Linux;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class LinNative
{
	static final String ARCH = "arm64";
	static final int READ = 63, WRITE = 64, OPEN = 56, CLOSE = 57, STAT = 79, FSTAT = 80, POLL = 73;
	static final int ACCESS = 48, GETPID = 172, FLOCK = 32, RENAME = 38, MKDIR = 34, UNLINK = 35;
	static final int READLINK = 78, CHMOD = 53, GETDENTS64 = 61, RENAMEAT2 = 276, WAIT4 = 260;
	static final int O_LARGEFILE = 0, STAT_BYTES = 128, ST_INO = 8, ST_MODE = 16, ST_SIZE = 48;
	private static final int LSEEK = 62, AT_FDCWD = -100, AT_SYMLINK_NOFOLLOW = 256, AT_REMOVEDIR = 512;
	static final int LSTAT = -1, RMDIR = -2;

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
		if (number == POLL)
			return (int) Linux.poll(a, (int) b, (int) c);

		if (number == OPEN)
		{
			//AArch64 uses different O_DIRECTORY and O_NOFOLLOW bits.
			b = (b & ~0x30000L) | ((b & 0x30000L) >> 2);
			return syscall(OPEN, AT_FDCWD, a, b, c, 0);
		}

		if (number == STAT || number == LSTAT)
			return syscall(STAT, AT_FDCWD, a, b, number == LSTAT ? AT_SYMLINK_NOFOLLOW : 0, 0);

		if (number == RMDIR || number == UNLINK)
			return syscall(UNLINK, AT_FDCWD, a, number == RMDIR ? AT_REMOVEDIR : 0, 0, 0);

		if (number == RENAME)
			return syscall(RENAME, AT_FDCWD, a, AT_FDCWD, b, 0);

		if (number == ACCESS || number == MKDIR || number == READLINK || number == CHMOD)
			return syscall(number, AT_FDCWD, a, b, c, 0);

		return (int) Linux.call(number, a, b, c);
	}

	static long seek(int handle, long offset, int origin)
	{
		return Linux.call(LSEEK, handle, offset, origin);
	}
}

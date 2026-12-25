package rte;

import kernel.linux.Linux;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class LinNative
{
	static final String ARCH = Linux.ARCH;
	static final int READ = 3, WRITE = 4, OPEN = 5, CLOSE = 6, WAIT4 = 7, UNLINK = 10, CHMOD = 15;
	static final int GETPID = 20, ACCESS = 33, RENAME = 128, FLOCK = 131, MKDIR = 136, RMDIR = 137;
	static final int SYSCTL = 202, POLL = 209, FSTAT = 551, FSTATAT = 552, GETDIRENTRIES = 554, REALPATHAT = 574;
	static final int AT_FDCWD = -100, AT_SYMLINK_NOFOLLOW = 0x200;

	//i386 adds a 32-bit extension before each 8-byte timespec.
	static final int STAT_BYTES = MAGIC.ptrSize == 4 ? 208 : 224, ST_INO = 8, ST_MODE = 24, ST_SIZE = MAGIC.ptrSize == 4 ? 96 : 112;

	static long stack(int index)
	{
		return Linux.argument(index);
	}

	static long environment()
	{
		return Linux.stack() + (stack(0) + 2) * MAGIC.ptrSize;
	}

	static byte readByte(long address)
	{
		return Linux.readByte(address);
	}

	static int syscall(int number, long a, long b, long c, long d, long e)
	{
		return (int) Linux.syscall(number, a, b, c, d, e, 0);
	}

	static int call(int number, long a, long b, long c)
	{
		return (int) Linux.call(number, a, b, c);
	}

	static int stat(String name, byte[] data, int flags)
	{
		byte[] path = LinuxPath.bytes(name);
		return path == null ? -22 : syscall(FSTATAT, AT_FDCWD, MAGIC.addr(path[0]), MAGIC.addr(data[0]), flags, 0);
	}

	static long seek(int handle, long offset, int origin)
	{
		return Linux.seek(handle, offset, origin);
	}
}

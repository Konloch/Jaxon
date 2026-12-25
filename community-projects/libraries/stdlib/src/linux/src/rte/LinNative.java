package rte;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class LinNative
{
	static final String ARCH = "x86";
	static final int READ = 3, WRITE = 4, OPEN = 5, CLOSE = 6, UNLINK = 10, CHMOD = 15;
	static final int GETPID = 20, ACCESS = 33, RENAME = 38, MKDIR = 39, RMDIR = 40, READLINK = 85;
	static final int FLOCK = 143, POLL = 168, STAT = 195, LSTAT = 196, FSTAT = 197, GETDENTS64 = 220, RENAMEAT2 = 353;
	static final int O_LARGEFILE = 0x8000;
	static final int WAIT4 = 114;
	private static final int LLSEEK = 140;

	// i386 uses the kernel's stat64 layout.
	static final int STAT_BYTES = 96, ST_MODE = 16, ST_SIZE = 44, ST_INO = 88;

	static long stack(int index)
	{
		int stack = MAGIC.rMem32(MAGIC.imageBase - 4);
		return (long) MAGIC.rMem32(stack + index * 4);
	}

	static long environment()
	{
		return MAGIC.rMem32(MAGIC.imageBase - 4) + (stack(0) + 2) * 4;
	}

	static byte readByte(long address)
	{
		return MAGIC.rMem8((int) address);
	}

	static int syscall(int number, int a, int b, int c, int d, int e)
	{
		int result = 0;

		MAGIC.inline(0x53, 0x56, 0x57); // push ebx, esi, edi
		MAGIC.inline(0x8B, 0x45); MAGIC.inlineOffset(1, number);
		MAGIC.inline(0x8B, 0x5D); MAGIC.inlineOffset(1, a);
		MAGIC.inline(0x8B, 0x4D); MAGIC.inlineOffset(1, b);
		MAGIC.inline(0x8B, 0x55); MAGIC.inlineOffset(1, c);
		MAGIC.inline(0x8B, 0x75); MAGIC.inlineOffset(1, d);
		MAGIC.inline(0x8B, 0x7D); MAGIC.inlineOffset(1, e);
		MAGIC.inline(0xCD, 0x80);
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, result);
		MAGIC.inline(0x5F, 0x5E, 0x5B); // pop edi, esi, ebx

		return result;
	}

	static int call(int number, int a, int b, int c)
	{
		int result;
		do
		{
			result = syscall(number, a, b, c, 0, 0);
		} while (result == -4 && number != CLOSE);

		return result;
	}

	static long seek(int handle, long offset, int origin)
	{
		long position = 0;
		if (syscall(LLSEEK, handle, (int) (offset >> 32), (int) offset, MAGIC.addr(position), origin) < 0)
			return -1;

		return position;
	}
}

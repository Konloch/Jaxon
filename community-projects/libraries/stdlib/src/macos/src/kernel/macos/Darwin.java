package kernel.macos;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class Darwin
{
	public static final String ARCH = Native.ARCH;
	public static final int CALLOC = 2, EXIT = 3, WRITE = 4, READ = 5, OPEN = 6, CLOSE = 7;
	public static final int STAT = 8, FSTAT = 9, LSEEK = 10, MKDIR = 11, REMOVE = 12, RENAME = 13;
	public static final int OPENDIR = 14, READDIR = 15, CLOSEDIR = 16, ERROR = 17;
	public static final int SOCKET = 18, SETSOCKOPT = 19, BIND = 20, CONNECT = 21, LISTEN = 22;
	public static final int ACCEPT = 23, GETSOCKNAME = 24, SEND = 25, RECV = 26, IOCTL = 27;
	public static final int POLL = 28, SHUTDOWN = 29, CLOCK_GETTIME = 30, FCNTL = 31;
	public static final int CLOCK_GETTIME_NSEC_NP = 32;
	public static final int GET_EXECUTABLE_PATH = 36, GETPID = 37, GETENV = 38, REALPATH = 39;
	public static final int LSTAT = 40, ACCESS = 41, CHMOD = 42, RENAMEX_NP = 43, FLOCK = 44, USLEEP = 45;
	public static final int DLOPEN = 46, DLSYM = 47, DLCLOSE = 48;

	public static long slot(int index)
	{
		return Native.slot(index);
	}

	public static long call(int index, long a, long b, long c)
	{
		return call5(index, a, b, c, 0, 0);
	}

	public static int errno()
	{
		return MAGIC.rMem32(call(ERROR, 0, 0, 0));
	}

	public static long call5(int index, long a, long b, long c, long d, long e)
	{
		return Native.call(Native.slot(index), a, b, c, d, e, 0);
	}

	public static void unwind(long frame, Throwable exception)
	{
		Native.unwind(frame, exception);
	}
}

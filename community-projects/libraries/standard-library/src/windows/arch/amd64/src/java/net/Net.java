package java.net;

import kernel.windows.Win64;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Net extends SocketHandle
{
	static final int AF_INET = 2, AF_INET6 = 23;
	private static final int SOCK_STREAM = 1, IPPROTO_IPV6 = 41, IPV6_V6ONLY = 27;
	private static final int FIONREAD = 0x4004667F, POLLRDNORM = 0x0100;
	private static boolean started;
	private static long[] handles;

	private static long WSAStartup;
	@SJC.WinDLL
	private static native int WSAStartup(int version, long data);

	private static long socket;
	@SJC.WinDLL
	private static native long socket(int family, int type, int protocol);

	private static long setsockopt;
	@SJC.WinDLL
	private static native int setsockopt(long fd, int level, int option, long data, int length);

	private static long bind;
	@SJC.WinDLL
	private static native int bind(long fd, long address, int length);

	private static long connect;
	@SJC.WinDLL
	private static native int connect(long fd, long address, int length);

	private static long listen;
	@SJC.WinDLL
	private static native int listen(long fd, int backlog);

	private static long accept;
	@SJC.WinDLL
	private static native long accept(long fd, long address, long length);

	private static long getsockname;
	@SJC.WinDLL
	private static native int getsockname(long fd, long address, long length);

	private static long recv;
	@SJC.WinDLL
	private static native int recv(long fd, long buffer, int length, int flags);

	private static long send;
	@SJC.WinDLL
	private static native int send(long fd, long buffer, int length, int flags);

	private static long ioctlsocket;
	@SJC.WinDLL
	private static native int ioctlsocket(long fd, int command, long value);

	private static long WSAPoll;
	@SJC.WinDLL
	private static native int WSAPoll(long descriptors, int count, int timeout);

	private static long shutdown;
	@SJC.WinDLL
	private static native int shutdown(long fd, int how);

	private static long closesocket;
	@SJC.WinDLL
	private static native int closesocket(long fd);

	private static void init() throws SocketException
	{
		if (started)
			return;
		long library = Win64.loadLibrary("ws2_32.dll");
		if (library == 0)
			throw new SocketException("Could not load Winsock");
		WSAStartup = Win64.loadFunction(library, "WSAStartup");
		socket = Win64.loadFunction(library, "socket");
		setsockopt = Win64.loadFunction(library, "setsockopt");
		bind = Win64.loadFunction(library, "bind");
		connect = Win64.loadFunction(library, "connect");
		listen = Win64.loadFunction(library, "listen");
		accept = Win64.loadFunction(library, "accept");
		getsockname = Win64.loadFunction(library, "getsockname");
		recv = Win64.loadFunction(library, "recv");
		send = Win64.loadFunction(library, "send");
		ioctlsocket = Win64.loadFunction(library, "ioctlsocket");
		WSAPoll = Win64.loadFunction(library, "WSAPoll");
		shutdown = Win64.loadFunction(library, "shutdown");
		closesocket = Win64.loadFunction(library, "closesocket");
		if (WSAStartup == 0 || socket == 0 || setsockopt == 0 || bind == 0 || connect == 0
				|| listen == 0 || accept == 0 || getsockname == 0 || recv == 0 || send == 0
				|| ioctlsocket == 0 || WSAPoll == 0 || shutdown == 0 || closesocket == 0)
			throw new SocketException("Could not load Winsock functions");
		byte[] data = new byte[408];
		if (WSAStartup(0x0202, MAGIC.addr(data[0])) != 0)
			throw new SocketException("Could not start Winsock");
		started = true;
	}

	private static int descriptor(long handle)
	{
		if (handle == -1)
			return -1;

		if (handles != null)
			for (int i = 0; i < handles.length; i++)
				if (handles[i] == -1)
				{
					handles[i] = handle;
					return i;
				}

		int used = handles == null ? 0 : handles.length;
		long[] expanded = new long[used == 0 ? 16 : used * 2];
		for (int i = 0; i < used; i++)
			expanded[i] = handles[i];

		expanded[used] = handle;
		for (int i = used + 1; i < expanded.length; i++)
			expanded[i] = -1;

		handles = expanded;
		return used;
	}

	@Override
	protected int family(boolean ipv6)
	{
		return ipv6 ? AF_INET6 : AF_INET;
	}

	@Override
	protected int create(boolean ipv6) throws SocketException
	{
		init();
		return descriptor(socket(ipv6 ? AF_INET6 : AF_INET, SOCK_STREAM, 0));
	}

	@Override
	protected int dualStack(int fd)
	{
		int off = 0;
		return setsockopt(handles[fd], IPPROTO_IPV6, IPV6_V6ONLY, MAGIC.addr(off), 4);
	}

	@Override
	protected int bindSocket(int fd, byte[] address, int size)
	{
		return bind(handles[fd], MAGIC.addr(address[0]), size);
	}

	@Override
	protected int connectSocket(int fd, byte[] address, int size)
	{
		return connect(handles[fd], MAGIC.addr(address[0]), size);
	}

	@Override
	protected int listenSocket(int fd, int backlog)
	{
		return listen(handles[fd], backlog);
	}

	@Override
	protected int acceptSocket(int fd, byte[] address)
	{
		int length = address.length;
		return descriptor(accept(handles[fd], MAGIC.addr(address[0]), MAGIC.addr(length)));
	}

	@Override
	protected int localAddress(int fd, byte[] address)
	{
		int length = address.length;
		return getsockname(handles[fd], MAGIC.addr(address[0]), MAGIC.addr(length));
	}

	@Override
	protected int receive(int fd, byte[] b, int off, int len)
	{
		return recv(handles[fd], MAGIC.addr(b[off]), len, 0);
	}

	@Override
	protected int sendBytes(int fd, byte[] b, int off, int len)
	{
		return send(handles[fd], MAGIC.addr(b[off]), len, 0);
	}

	@Override
	protected int pending(int fd)
	{
		int count = 0;
		return ioctlsocket(handles[fd], FIONREAD, MAGIC.addr(count)) < 0 ? -1 : count;
	}

	@Override
	protected int pollInput(int fd, int timeout)
	{
		long[] pollfd = new long[2];
		pollfd[0] = handles[fd];
		pollfd[1] = POLLRDNORM;
		return WSAPoll(MAGIC.addr(pollfd[0]), 1, timeout);
	}

	@Override
	protected int shutdownWrite(int fd)
	{
		return shutdown(handles[fd], 1);
	}

	@Override
	protected int closeSocket(int fd)
	{
		int result = closesocket(handles[fd]);
		handles[fd] = -1;
		return result;
	}
}

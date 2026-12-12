package java.net;

import kernel.windows.Win32;

/**
 * @author Konloch
 * @since 12/8/2026
 */
class Net extends SocketHandle
{
	static final int AF_INET = 2, AF_INET6 = 23;
	private static final int SOCK_STREAM = 1, IPPROTO_IPV6 = 41, IPV6_V6ONLY = 27;
	private static final int FIONREAD = 0x4004667F, POLLRDNORM = 0x0100;
	private static boolean started;

	private static int WSAStartup;
	@SJC.WinDLL
	private static native int WSAStartup(int version, int data);

	private static int socket;
	@SJC.WinDLL
	private static native int socket(int family, int type, int protocol);

	private static int setsockopt;
	@SJC.WinDLL
	private static native int setsockopt(int fd, int level, int option, int data, int length);

	private static int bind;
	@SJC.WinDLL
	private static native int bind(int fd, int address, int length);

	private static int connect;
	@SJC.WinDLL
	private static native int connect(int fd, int address, int length);

	private static int listen;
	@SJC.WinDLL
	private static native int listen(int fd, int backlog);

	private static int accept;
	@SJC.WinDLL
	private static native int accept(int fd, int address, int length);

	private static int getsockname;
	@SJC.WinDLL
	private static native int getsockname(int fd, int address, int length);

	private static int recv;
	@SJC.WinDLL
	private static native int recv(int fd, int buffer, int length, int flags);

	private static int send;
	@SJC.WinDLL
	private static native int send(int fd, int buffer, int length, int flags);

	private static int ioctlsocket;
	@SJC.WinDLL
	private static native int ioctlsocket(int fd, int command, int value);

	private static int WSAPoll;
	@SJC.WinDLL
	private static native int WSAPoll(int descriptors, int count, int timeout);

	private static int shutdown;
	@SJC.WinDLL
	private static native int shutdown(int fd, int how);

	private static int closesocket;
	@SJC.WinDLL
	private static native int closesocket(int fd);

	private static void init() throws SocketException
	{
		if (started)
			return;
		int library = Win32.loadLibrary("ws2_32.dll");
		if (library == 0)
			throw new SocketException("Could not load Winsock");
		WSAStartup = Win32.loadFunction(library, "WSAStartup");
		socket = Win32.loadFunction(library, "socket");
		setsockopt = Win32.loadFunction(library, "setsockopt");
		bind = Win32.loadFunction(library, "bind");
		connect = Win32.loadFunction(library, "connect");
		listen = Win32.loadFunction(library, "listen");
		accept = Win32.loadFunction(library, "accept");
		getsockname = Win32.loadFunction(library, "getsockname");
		recv = Win32.loadFunction(library, "recv");
		send = Win32.loadFunction(library, "send");
		ioctlsocket = Win32.loadFunction(library, "ioctlsocket");
		WSAPoll = Win32.loadFunction(library, "WSAPoll");
		shutdown = Win32.loadFunction(library, "shutdown");
		closesocket = Win32.loadFunction(library, "closesocket");
		if (WSAStartup == 0 || socket == 0 || setsockopt == 0 || bind == 0 || connect == 0
				|| listen == 0 || accept == 0 || getsockname == 0 || recv == 0 || send == 0
				|| ioctlsocket == 0 || WSAPoll == 0 || shutdown == 0 || closesocket == 0)
			throw new SocketException("Could not load Winsock functions");
		byte[] data = new byte[400];
		if (WSAStartup(0x0202, MAGIC.addr(data[0])) != 0)
			throw new SocketException("Could not start Winsock");
		started = true;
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
		return socket(ipv6 ? AF_INET6 : AF_INET, SOCK_STREAM, 0);
	}

	@Override
	protected int dualStack(int fd)
	{
		int off = 0;
		return setsockopt(fd, IPPROTO_IPV6, IPV6_V6ONLY, MAGIC.addr(off), 4);
	}

	@Override
	protected int bindSocket(int fd, byte[] address, int size)
	{
		return bind(fd, MAGIC.addr(address[0]), size);
	}

	@Override
	protected int connectSocket(int fd, byte[] address, int size)
	{
		return connect(fd, MAGIC.addr(address[0]), size);
	}

	@Override
	protected int listenSocket(int fd, int backlog)
	{
		return listen(fd, backlog);
	}

	@Override
	protected int acceptSocket(int fd, byte[] address)
	{
		int length = address.length;
		return accept(fd, MAGIC.addr(address[0]), MAGIC.addr(length));
	}

	@Override
	protected int localAddress(int fd, byte[] address)
	{
		int length = address.length;
		return getsockname(fd, MAGIC.addr(address[0]), MAGIC.addr(length));
	}

	@Override
	protected int receive(int fd, byte[] b, int off, int len)
	{
		return recv(fd, MAGIC.addr(b[off]), len, 0);
	}

	@Override
	protected int sendBytes(int fd, byte[] b, int off, int len)
	{
		return send(fd, MAGIC.addr(b[off]), len, 0);
	}

	@Override
	protected int pending(int fd)
	{
		int count = 0;
		return ioctlsocket(fd, FIONREAD, MAGIC.addr(count)) < 0 ? -1 : count;
	}

	@Override
	protected int pollInput(int fd, int timeout)
	{
		long pollfd = (fd & 0xFFFFFFFFL) | ((long) POLLRDNORM << 32);
		return WSAPoll(MAGIC.addr(pollfd), 1, timeout);
	}

	@Override
	protected int shutdownWrite(int fd)
	{
		return shutdown(fd, 1);
	}

	@Override
	protected int closeSocket(int fd)
	{
		return closesocket(fd);
	}
}

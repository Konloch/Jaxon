package kernel.windows;

import java.net.SocketException;
import java.net.SocketHandle;

/**
 * @author Konloch
 * @since 12/8/2026
 */
final class WinSocket extends SocketHandle
{
	private static final int AF_INET = 2, AF_INET6 = 23;
	private static final int SOCK_STREAM = 1, IPPROTO_IPV6 = 41, IPV6_V6ONLY = 27;
	private static final int FIONREAD = 0x4004667F, POLLRDNORM = 0x0100;
	private static boolean started;

	@Import("ws2_32.dll")
	private static native int WSAStartup(int version, int data);

	@Import("ws2_32.dll")
	private static native int socket(int family, int type, int protocol);

	@Import("ws2_32.dll")
	private static native int setsockopt(int fd, int level, int option, int data, int length);

	@Import("ws2_32.dll")
	private static native int bind(int fd, int address, int length);

	@Import("ws2_32.dll")
	private static native int connect(int fd, int address, int length);

	@Import("ws2_32.dll")
	private static native int listen(int fd, int backlog);

	@Import("ws2_32.dll")
	private static native int accept(int fd, int address, int length);

	@Import("ws2_32.dll")
	private static native int getsockname(int fd, int address, int length);

	@Import("ws2_32.dll")
	private static native int recv(int fd, int buffer, int length, int flags);

	@Import("ws2_32.dll")
	private static native int send(int fd, int buffer, int length, int flags);

	@Import("ws2_32.dll")
	private static native int ioctlsocket(int fd, int command, int value);

	@Import("ws2_32.dll")
	private static native int WSAPoll(int descriptors, int count, int timeout);

	@Import("ws2_32.dll")
	private static native int shutdown(int fd, int how);

	@Import("ws2_32.dll")
	private static native int closesocket(int fd);

	private static void init() throws SocketException
	{
		if (started)
			return;

		byte[] data = new byte[400];

		try
		{
			if (WSAStartup(0x0202, MAGIC.addr(data[0])) != 0)
				throw new SocketException("Could not start Winsock");
		}
		catch (RuntimeException e)
		{
			throw new SocketException(e.getMessage());
		}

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

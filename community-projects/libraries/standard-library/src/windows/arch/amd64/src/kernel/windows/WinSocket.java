package kernel.windows;

import java.net.SocketException;
import java.net.SocketHandle;

/**
 * @author Konloch
 * @since 12/10/2026
 */
final class WinSocket extends SocketHandle
{
	private static final int AF_INET = 2, AF_INET6 = 23;
	private static final int SOCK_STREAM = 1, IPPROTO_IPV6 = 41, IPV6_V6ONLY = 27;
	private static final int FIONREAD = 0x4004667F, POLLRDNORM = 0x0100;
	private static boolean started;
	private static long[] handles;

	@Import("ws2_32.dll")
	private static native int WSAStartup(int version, long data);

	@Import("ws2_32.dll")
	private static native long socket(int family, int type, int protocol);

	@Import("ws2_32.dll")
	private static native int setsockopt(long fd, int level, int option, long data, int length);

	@Import("ws2_32.dll")
	private static native int bind(long fd, long address, int length);

	@Import("ws2_32.dll")
	private static native int connect(long fd, long address, int length);

	@Import("ws2_32.dll")
	private static native int listen(long fd, int backlog);

	@Import("ws2_32.dll")
	private static native long accept(long fd, long address, long length);

	@Import("ws2_32.dll")
	private static native int getsockname(long fd, long address, long length);

	@Import("ws2_32.dll")
	private static native int recv(long fd, long buffer, int length, int flags);

	@Import("ws2_32.dll")
	private static native int send(long fd, long buffer, int length, int flags);

	@Import("ws2_32.dll")
	private static native int ioctlsocket(long fd, int command, long value);

	@Import("ws2_32.dll")
	private static native int WSAPoll(long descriptors, int count, int timeout);

	@Import("ws2_32.dll")
	private static native int shutdown(long fd, int how);

	@Import("ws2_32.dll")
	private static native int closesocket(long fd);

	private static void init() throws SocketException
	{
		if (started)
			return;

		byte[] data = new byte[408];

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

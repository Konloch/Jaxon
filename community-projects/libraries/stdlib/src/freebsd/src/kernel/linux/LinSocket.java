package kernel.linux;

import java.net.SocketHandle;

/**
 * @author Konloch
 * @date 12/21/2026
 */
final class LinSocket extends SocketHandle
{
	private static final int AF_INET = 2, AF_INET6 = 28;
	private static final int READ = 3, CLOSE = 6, POLL = 209, IOCTL = 54;
	private static final int SOCKET = 97, CONNECT = 98, SENDTO = 133, SHUTDOWN = 134, BIND = 104;
	private static final int LISTEN = 106, GETSOCKNAME = 32, SETSOCKOPT = 105, ACCEPT4 = 541;
	private static final int SOCK_STREAM = 1, SOCK_CLOEXEC = 0x10000000, MSG_NOSIGNAL = 0x20000;
	private static final int IPPROTO_IPV6 = 41, IPV6_V6ONLY = 27, FIONREAD = 0x4004667F;
	private static final int CLOCK_MONOTONIC = 4, EINTR = -4, EISCONN = -56;
	private final LinClock clock = new LinClock();

	private static int call(int number, long a, long b, long c, long d, long e)
	{
		int result;
		do
		{
			result = (int) Linux.syscall(number, a, b, c, d, e, 0);
		} while (result == EINTR);

		return result;
	}

	@Override
	protected int family(boolean ipv6)
	{
		return ipv6 ? AF_INET6 : AF_INET;
	}

	@Override
	protected int create(boolean ipv6)
	{
		int result = (int) Linux.call(SOCKET, family(ipv6), SOCK_STREAM | SOCK_CLOEXEC, 0);
		return result < 0 ? -1 : result;
	}

	@Override
	protected int dualStack(int fd)
	{
		int off = 0;
		return call(SETSOCKOPT, fd, IPPROTO_IPV6, IPV6_V6ONLY, MAGIC.addr(off), 4);
	}

	@Override
	protected int bindSocket(int fd, byte[] address, int size)
	{
		address[1] = address[0];
		address[0] = (byte) size;
		return (int) Linux.call(BIND, fd, MAGIC.addr(address[0]), size);
	}

	@Override
	protected int connectSocket(int fd, byte[] address, int size)
	{
		address[1] = address[0];
		address[0] = (byte) size;
		int result = (int) Linux.call(CONNECT, fd, MAGIC.addr(address[0]), size);
		return result == EISCONN ? 0 : result;
	}

	@Override
	protected int listenSocket(int fd, int backlog)
	{
		return (int) Linux.call(LISTEN, fd, backlog, 0);
	}

	@Override
	protected int acceptSocket(int fd, byte[] address)
	{
		int length = address.length;
		int result = call(ACCEPT4, fd, MAGIC.addr(address[0]), MAGIC.addr(length), SOCK_CLOEXEC, 0);
		return result < 0 ? -1 : result;
	}

	@Override
	protected int localAddress(int fd, byte[] address)
	{
		int length = address.length;
		return (int) Linux.call(GETSOCKNAME, fd, MAGIC.addr(address[0]), MAGIC.addr(length));
	}

	@Override
	protected int receive(int fd, byte[] b, int off, int len)
	{
		return (int) Linux.call(READ, fd, MAGIC.addr(b[off]), len);
	}

	@Override
	protected int sendBytes(int fd, byte[] b, int off, int len)
	{
		return call(SENDTO, fd, MAGIC.addr(b[off]), len, MSG_NOSIGNAL, 0);
	}

	@Override
	protected int pending(int fd)
	{
		int count = 0;
		return Linux.call(IOCTL, fd, FIONREAD, MAGIC.addr(count)) < 0 ? -1 : count;
	}

	@Override
	protected int pollInput(int fd, int timeout)
	{
		long pollfd = (fd & 0xFFFFFFFFL) | (1L << 32);
		long deadline = clock.millis(CLOCK_MONOTONIC) + timeout;

		for (;;)
		{
			int result = (int) Linux.syscall(POLL, MAGIC.addr(pollfd), 1, timeout, 0, 0, 0);
			if (result != EINTR)
				return result;

			long left = deadline - clock.millis(CLOCK_MONOTONIC);
			if (left <= 0)
				return 0;

			timeout = (int) left;
		}
	}

	@Override
	protected int shutdownWrite(int fd)
	{
		return (int) Linux.call(SHUTDOWN, fd, 1, 0);
	}

	@Override
	protected int closeSocket(int fd)
	{
		int result = (int) Linux.call(CLOSE, fd, 0, 0);
		return result == EINTR ? 0 : result;
	}
}

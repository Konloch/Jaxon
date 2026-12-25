package kernel.linux;

import java.net.SocketHandle;

/**
 * @author Konloch
 * @since 12/8/2026
 */
final class LinSocket extends SocketHandle
{
	private static final int AF_INET = 2, AF_INET6 = 10;
	private static final int READ = 3, CLOSE = 6, IOCTL = 54, SOCKETCALL = 102, POLL = 168, CLOCK_GETTIME = 265;
	private static final int SOCKET = 1, BIND = 2, CONNECT = 3, LISTEN = 4, ACCEPT4 = 18;
	private static final int GETSOCKNAME = 6, SEND = 9, SHUTDOWN = 13, SETSOCKOPT = 14;
	private static final int SOCK_STREAM = 1, SOCK_CLOEXEC = 0x80000, MSG_NOSIGNAL = 0x4000;
	private static final int IPPROTO_IPV6 = 41, IPV6_V6ONLY = 26, FIONREAD = 0x541B;
	private static final int EINTR = -4, EISCONN = -106;
	private final int[] args = new int[5];

	private static int syscall(int number, int a, int b, int c)
	{
		int result = 0;
		MAGIC.inline(0x53);
		MAGIC.inline(0x8B, 0x45); MAGIC.inlineOffset(1, number);
		MAGIC.inline(0x8B, 0x5D); MAGIC.inlineOffset(1, a);
		MAGIC.inline(0x8B, 0x4D); MAGIC.inlineOffset(1, b);
		MAGIC.inline(0x8B, 0x55); MAGIC.inlineOffset(1, c);
		MAGIC.inline(0xCD, 0x80);
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, result);
		MAGIC.inline(0x5B);
		return result;
	}

	private int call(int op, int a, int b, int c, int d, int e)
	{
		args[0] = a;
		args[1] = b;
		args[2] = c;
		args[3] = d;
		args[4] = e;
		int result;
		do
		{
			result = syscall(SOCKETCALL, op, MAGIC.addr(args[0]), 0);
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
		int result = call(SOCKET, ipv6 ? AF_INET6 : AF_INET, SOCK_STREAM | SOCK_CLOEXEC, 0, 0, 0);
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
		return call(BIND, fd, MAGIC.addr(address[0]), size, 0, 0);
	}

	@Override
	protected int connectSocket(int fd, byte[] address, int size)
	{
		int result = call(CONNECT, fd, MAGIC.addr(address[0]), size, 0, 0);
		return result == EISCONN ? 0 : result;
	}

	@Override
	protected int listenSocket(int fd, int backlog)
	{
		return call(LISTEN, fd, backlog, 0, 0, 0);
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
		return call(GETSOCKNAME, fd, MAGIC.addr(address[0]), MAGIC.addr(length), 0, 0);
	}

	@Override
	protected int receive(int fd, byte[] b, int off, int len)
	{
		int n;
		do
		{
			n = syscall(READ, fd, MAGIC.addr(b[off]), len);
		} while (n == EINTR);
		return n;
	}

	@Override
	protected int sendBytes(int fd, byte[] b, int off, int len)
	{
		return call(SEND, fd, MAGIC.addr(b[off]), len, MSG_NOSIGNAL, 0);
	}

	@Override
	protected int pending(int fd)
	{
		int count = 0;
		return syscall(IOCTL, fd, FIONREAD, MAGIC.addr(count)) < 0 ? -1 : count;
	}

	private static long millis()
	{
		long timespec = 0;
		syscall(CLOCK_GETTIME, 1, MAGIC.addr(timespec), 0);
		return (timespec & 0xFFFFFFFFL) * 1000 + (int) (timespec >>> 32) / 1000000;
	}

	@Override
	protected int pollInput(int fd, int timeout)
	{
		long pollfd = (fd & 0xFFFFFFFFL) | (1L << 32);
		long deadline = millis() + timeout;
		for (;;)
		{
			int result = syscall(POLL, MAGIC.addr(pollfd), 1, timeout);
			if (result != EINTR)
				return result;
			long left = deadline - millis();
			if (left <= 0)
				return 0;
			timeout = (int) left;
		}
	}

	@Override
	protected int shutdownWrite(int fd)
	{
		return call(SHUTDOWN, fd, 1, 0, 0, 0);
	}

	@Override
	protected int closeSocket(int fd)
	{
		int result = syscall(CLOSE, fd, 0, 0);
		return result == EINTR ? 0 : result;
	}
}

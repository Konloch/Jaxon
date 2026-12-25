package kernel.macos;

import java.net.SocketHandle;

/**
 * @author Konloch
 * @since 12/10/2026
 */
final class MacSocket extends SocketHandle
{
	private static final int AF_INET = 2, AF_INET6 = 30;
	private static final int SOCK_STREAM = 1, SOL_SOCKET = 0xFFFF, SO_NOSIGPIPE = 0x1022;
	private static final int IPPROTO_IPV6 = 41, IPV6_V6ONLY = 27, FIONREAD = 0x4004667F;
	private static final int F_SETFD = 2, FD_CLOEXEC = 1, EINTR = 4, EISCONN = 56;

	private static int configure(int fd)
	{
		if(fd < 0)
			return -1;

		int on = 1;
		if((int) Darwin.call(Darwin.FCNTL, fd, F_SETFD, FD_CLOEXEC) < 0 ||
				(int) Darwin.call5(Darwin.SETSOCKOPT, fd, SOL_SOCKET, SO_NOSIGPIPE, MAGIC.addr(on), 4) < 0)
		{
			Darwin.call(Darwin.CLOSE, fd, 0, 0);
			return -1;
		}

		return fd;
	}

	@Override
	protected int family(boolean ipv6)
	{
		return ipv6 ? AF_INET6 : AF_INET;
	}

	@Override
	protected int create(boolean ipv6)
	{
		return configure((int) Darwin.call(Darwin.SOCKET, ipv6 ? AF_INET6 : AF_INET, SOCK_STREAM, 0));
	}

	@Override
	protected int dualStack(int fd)
	{
		int off = 0;
		return (int) Darwin.call5(Darwin.SETSOCKOPT, fd, IPPROTO_IPV6, IPV6_V6ONLY, MAGIC.addr(off), 4);
	}

	private static long nativeAddress(byte[] address, int size)
	{
		//Darwin puts sa_len before sa_family. Ports and addresses keep their offsets.
		address[1] = address[0];
		address[0] = (byte) size;

		return MAGIC.addr(address[0]);
	}

	@Override
	protected int bindSocket(int fd, byte[] address, int size)
	{
		return (int) Darwin.call(Darwin.BIND, fd, nativeAddress(address, size), size);
	}

	@Override
	protected int connectSocket(int fd, byte[] address, int size)
	{
		long p = nativeAddress(address, size);
		int result, error;

		do
		{
			result = (int) Darwin.call(Darwin.CONNECT, fd, p, size);
			error = result < 0 ? Darwin.errno() : 0;
		} while(error == EINTR);

		return error == EISCONN ? 0 : result;
	}

	@Override
	protected int listenSocket(int fd, int backlog)
	{
		return (int) Darwin.call(Darwin.LISTEN, fd, backlog, 0);
	}

	@Override
	protected int acceptSocket(int fd, byte[] address)
	{
		int result, length;

		do
		{
			length = address.length;
			result = (int) Darwin.call(Darwin.ACCEPT, fd, MAGIC.addr(address[0]), MAGIC.addr(length));
		} while(result < 0 && Darwin.errno() == EINTR);

		return configure(result);
	}

	@Override
	protected int localAddress(int fd, byte[] address)
	{
		int length = address.length;
		return (int) Darwin.call(Darwin.GETSOCKNAME, fd, MAGIC.addr(address[0]), MAGIC.addr(length));
	}

	private static int transfer(int operation, int fd, byte[] buffer, int off, int len)
	{
		int n;
		do
		{
			n = (int) Darwin.call5(operation, fd, MAGIC.addr(buffer[off]), len, 0, 0);
		} while(n < 0 && Darwin.errno() == EINTR);

		return n;
	}

	@Override
	protected int receive(int fd, byte[] b, int off, int len)
	{
		return transfer(Darwin.RECV, fd, b, off, len);
	}

	@Override
	protected int sendBytes(int fd, byte[] b, int off, int len)
	{
		return transfer(Darwin.SEND, fd, b, off, len);
	}

	@Override
	protected int pending(int fd)
	{
		int count = 0;
		return (int) Darwin.call(Darwin.IOCTL, fd, FIONREAD, MAGIC.addr(count)) < 0 ? -1 : count;
	}

	private static long millis()
	{
		long nanos = Darwin.call(Darwin.CLOCK_GETTIME_NSEC_NP, 6, 0, 0);
		if(nanos > 0)
			return nanos / 1000000;

		long[] time = new long[2];
		if((int) Darwin.call(Darwin.CLOCK_GETTIME, 6, MAGIC.addr(time[0]), 0) < 0)
			return -1;

		return time[0] * 1000 + time[1] / 1000000;
	}

	@Override
	protected int pollInput(int fd, int timeout)
	{
		long pollfd = (fd & 0xFFFFFFFFL) | (1L << 32);
		long start = millis();
		if(start < 0)
			return -1;

		long deadline = start + timeout;

		for(;;)
		{
			int result = (int) Darwin.call(Darwin.POLL, MAGIC.addr(pollfd), 1, timeout);
			if(result >= 0 || Darwin.errno() != EINTR)
				return result;

			long now = millis();
			if(now < 0)
				return -1;
			if(now >= deadline)
				return 0;

			timeout = (int) (deadline - now);
		}
	}

	@Override
	protected int shutdownWrite(int fd)
	{
		return (int) Darwin.call(Darwin.SHUTDOWN, fd, 1, 0);
	}

	@Override
	protected int closeSocket(int fd)
	{
		return (int) Darwin.call(Darwin.CLOSE, fd, 0, 0);
	}
}

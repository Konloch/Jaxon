package java.net;

import java.io.IOException;
import java.platform.Network;

/**
 * One stream socket. Drivers return a descriptor or -1 from create and acceptSocket.
 * The address buffer starts with the family byte and a reserved byte, followed by the
 * port in network byte order. IPv4 bytes begin at offset 4 and IPv6 bytes at offset 8.
 * Drivers translate the buffer at the native boundary when their platform requires it.
 *
 * @author Konloch
 * @since 12/8/2026
 */
public abstract class SocketHandle
{
	private Network network;
	int fd = -1;
	int localPort;
	int remotePort;
	int timeout;
	private final byte[] address = new byte[28];

	protected abstract int family(boolean ipv6);
	protected abstract int create(boolean ipv6) throws SocketException;
	protected abstract int dualStack(int fd);
	protected abstract int bindSocket(int fd, byte[] address, int size);
	protected abstract int connectSocket(int fd, byte[] address, int size);
	protected abstract int listenSocket(int fd, int backlog);
	protected abstract int acceptSocket(int fd, byte[] address);
	protected abstract int localAddress(int fd, byte[] address);
	protected abstract int receive(int fd, byte[] b, int off, int len);
	protected abstract int sendBytes(int fd, byte[] b, int off, int len);
	protected abstract int pending(int fd);
	protected abstract int pollInput(int fd, int timeout);
	protected abstract int shutdownWrite(int fd);
	protected abstract int closeSocket(int fd);

	static SocketHandle allocate(Network network)
	{
		SocketHandle socket = network.createSocket();

		if(socket == null || socket.network != null)
			throw new IllegalArgumentException("Network must provide a new socket handle");

		socket.network = network;
		return socket;
	}

	void open(InetAddress host, int port, boolean server, int backlog) throws IOException
	{
		if (port < 0 || port > 65535)
			throw new IllegalArgumentException("Invalid port");
		byte[] ip = host == null ? null : host.getAddress();
		boolean ipv6 = ip == null || ip.length == 16;
		fd = create(ipv6);
		if (ip == null)
		{
			if (fd != -1 && dualStack(fd) < 0)
				close();
			if (fd == -1)
			{
				ipv6 = false;
				fd = create(false);
			}
		}
		if (fd == -1)
			throw new SocketException("Could not create socket");

		boolean ready = false;
		try
		{
			address[0] = (byte) family(ipv6);
			address[2] = (byte) (port >>> 8);
			address[3] = (byte) port;
			if (ip != null)
				Arrays.copy(ip, 0, address, ipv6 ? 8 : 4, ip.length);
			int size = ipv6 ? 28 : 16;
			if (server)
			{
				if (bindSocket(fd, address, size) < 0)
					throw new BindException("Could not bind socket");
				if (listenSocket(fd, backlog > 0 ? backlog : 50) < 0)
					throw new SocketException("Could not listen on socket");
			}
			else
			{
				if (connectSocket(fd, address, size) < 0)
					throw new ConnectException("Could not connect socket");
				remotePort = port;
			}
			if (localAddress(fd, address) < 0)
				throw new SocketException("Could not get local port");
			localPort = portFromAddress();
			ready = true;
		}
		finally
		{
			if (!ready)
				close();
		}
	}

	private int portFromAddress()
	{
		return ((address[2] & 255) << 8) | (address[3] & 255);
	}

	SocketHandle accept() throws IOException
	{
		waitForInput();

		SocketHandle peer = allocate(network);
		int handle = acceptSocket(fd, address);
		if (handle == -1)
			throw new SocketException("Could not accept connection");

		peer.fd = handle;
		peer.remotePort = portFromAddress();
		peer.localPort = localPort;
		return peer;
	}

	void checkOpen() throws SocketException
	{
		if (fd == -1)
			throw new SocketException("Socket closed");
	}

	void setTimeout(int millis) throws SocketException
	{
		checkOpen();
		if (millis < 0)
			throw new IllegalArgumentException("Negative timeout");
		timeout = millis;
	}

	void waitForInput() throws IOException
	{
		checkOpen();
		if (timeout > 0)
		{
			int result = pollInput(fd, timeout);
			if (result == 0)
				throw new SocketTimeoutException("Socket timed out");
			if (result < 0)
				throw new SocketException("Could not poll socket");
		}
	}

	void close() throws SocketException
	{
		int handle = fd;
		fd = -1;
		if (handle != -1 && closeSocket(handle) < 0)
			throw new SocketException("Could not close socket");
	}
}

package java.net;

import java.io.Closeable;
import java.io.IOException;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class ServerSocket implements Closeable
{
	private final SocketHandle socket = SocketHandle.allocate(Platform.network());

	public ServerSocket(int port) throws IOException
	{
		this(port, 50, null);
	}

	public ServerSocket(int port, int backlog) throws IOException
	{
		this(port, backlog, null);
	}

	public ServerSocket(int port, int backlog, InetAddress bindAddr) throws IOException
	{
		socket.open(bindAddr, port, true, backlog);
	}

	public Socket accept() throws IOException
	{
		return new Socket(socket.accept());
	}

	public int getLocalPort()
	{
		return socket.localPort;
	}

	public boolean isClosed()
	{
		return socket.fd == -1;
	}

	public void setSoTimeout(int timeout) throws SocketException
	{
		socket.setTimeout(timeout);
	}

	public int getSoTimeout() throws IOException
	{
		socket.checkOpen();
		return socket.timeout;
	}

	public void close() throws IOException
	{
		socket.close();
	}
}

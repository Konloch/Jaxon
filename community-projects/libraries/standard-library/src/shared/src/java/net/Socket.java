package java.net;

import java.io.*;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class Socket implements Closeable
{
	private final SocketHandle socket;
	private InputStream input;
	private OutputStream output;
	private boolean outputShutdown;

	public Socket(InetAddress address, int port) throws IOException
	{
		socket = SocketHandle.allocate(Platform.network());
		socket.open(address == null ? InetAddress.getLoopbackAddress() : address, port, false, 0);
	}

	Socket(SocketHandle socket)
	{
		this.socket = socket;
	}

	public InputStream getInputStream() throws IOException
	{
		socket.checkOpen();
		if (input == null)
			input = new Input(this);
		return input;
	}

	public OutputStream getOutputStream() throws IOException
	{
		checkOutput();
		if (output == null)
			output = new Output(this);
		return output;
	}

	private void checkOutput() throws SocketException
	{
		socket.checkOpen();
		if (outputShutdown)
			throw new SocketException("Socket output is shut down");
	}

	public void shutdownOutput() throws IOException
	{
		checkOutput();
		if (socket.shutdownWrite(socket.fd) < 0)
			throw new SocketException("Could not shut down output");
		outputShutdown = true;
	}

	public int getPort()
	{
		return socket.remotePort;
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

	public int getSoTimeout() throws SocketException
	{
		socket.checkOpen();
		return socket.timeout;
	}

	public void close() throws IOException
	{
		socket.close();
	}

	private static void checkBuffer(byte[] b, int off, int len)
	{
		if (b == null)
			throw new NullPointerException("Buffer is null");
		if (off < 0 || len < 0 || off > b.length - len)
			throw new IndexOutOfBoundsException("Invalid buffer range");
	}

	private static class Input extends InputStream
	{
		private final Socket peer;
		private final byte[] single = new byte[1];

		Input(Socket peer)
		{
			this.peer = peer;
		}

		@Override
		public int read() throws IOException
		{
			return read(single, 0, 1) == -1 ? -1 : single[0] & 255;
		}

		@Override
		public int read(byte[] b, int off, int len) throws IOException
		{
			checkBuffer(b, off, len);
			SocketHandle socket = peer.socket;
			socket.checkOpen();
			if (len == 0)
				return 0;
			socket.waitForInput();
			int n = socket.receive(socket.fd, b, off, len);
			if (n < 0)
				throw new SocketException("Could not read socket");
			return n == 0 ? -1 : n;
		}

		@Override
		public int available() throws IOException
		{
			SocketHandle socket = peer.socket;
			socket.checkOpen();
			int n = socket.pending(socket.fd);
			if (n < 0)
				throw new SocketException("Could not get available bytes");
			return n;
		}

		@Override
		public void close() throws IOException
		{
			peer.close();
		}
	}

	private static class Output extends OutputStream
	{
		private final Socket peer;
		private final byte[] single = new byte[1];

		Output(Socket peer)
		{
			this.peer = peer;
		}

		@Override
		public void write(int b) throws IOException
		{
			single[0] = (byte) b;
			write(single, 0, 1);
		}

		@Override
		public void write(byte[] b, int off, int len) throws IOException
		{
			checkBuffer(b, off, len);
			peer.checkOutput();
			SocketHandle socket = peer.socket;
			while (len > 0)
			{
				int n = socket.sendBytes(socket.fd, b, off, len);
				if (n <= 0)
					throw new SocketException("Could not write socket");
				off += n;
				len -= n;
			}
		}

		@Override
		public void close() throws IOException
		{
			peer.close();
		}
	}
}

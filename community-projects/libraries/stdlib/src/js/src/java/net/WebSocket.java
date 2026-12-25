package java.net;

import java.io.Closeable;
import java.platform.WebSocketHandle;

/**
 * A nonblocking text connection. Poll isOpen() before sending and call close()
 * when the application no longer needs the connection or its queued messages.
 *
 * @author Konloch
 * @date 12/17/2026
 */
public final class WebSocket implements Closeable
{
	private final String address;
	private WebSocketHandle socket;
	private boolean closed, failed;
	private int code;

	public WebSocket(String address)
	{
		if (address == null)
			throw new NullPointerException("Missing WebSocket address");

		this.address = address;
	}

	public void connect()
	{
		if (socket != null || closed)
			throw new IllegalStateException("WebSocket already used");

		try
		{
			socket = new WebSocketHandle(address);
		}
		catch (IllegalStateException e)
		{
			closed = failed = true;
			throw e;
		}
	}

	public boolean isOpen()
	{
		return socket != null && socket.isOpen();
	}

	public boolean isClosed()
	{
		return closed || socket != null && socket.isClosed();
	}

	public boolean hasError()
	{
		return socket == null ? failed : socket.hasError();
	}

	public int getCloseCode()
	{
		return socket == null ? code : socket.getCloseCode();
	}

	public boolean hasMessage()
	{
		if (socket == null)
			return false;

		if (socket.hasMessage())
			return true;

		if (socket.isClosed())
			close();

		return false;
	}

	/**
	 * Returns the oldest queued text message, or null when the queue is empty.
	 */
	public String read()
	{
		return hasMessage() ? socket.read() : null;
	}

	public void send(String message)
	{
		if (message == null)
			throw new NullPointerException("Missing WebSocket message");

		if (!isOpen())
			throw new IllegalStateException("WebSocket is not open");

		socket.write(message);
	}

	@Override
	public void close()
	{
		closed = true;

		if (socket == null)
			return;

		failed = socket.hasError();
		code = socket.getCloseCode();
		WebSocketHandle handle = socket;
		socket = null;
		handle.close();
	}
}

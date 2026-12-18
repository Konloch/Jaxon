package java.net;

import java.io.Closeable;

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
	private final WebSocketHandle socket = new WebSocketHandle();

	public WebSocket(String address)
	{
		if (address == null)
			throw new NullPointerException("Missing WebSocket address");

		this.address = address;
	}

	public void connect()
	{
		socket.open(address);
	}

	public boolean isOpen()
	{
		return socket.isOpen();
	}

	public boolean isClosed()
	{
		return socket.isClosed();
	}

	public boolean hasError()
	{
		return socket.hasError();
	}

	public int getCloseCode()
	{
		return socket.getCloseCode();
	}

	public boolean hasMessage()
	{
		return socket.pending() >= 0;
	}

	/**
	 * Returns the oldest queued text message, or null when the queue is empty.
	 */
	public String read()
	{
		return socket.read();
	}

	public void send(String message)
	{
		socket.write(message);
	}

	@Override
	public void close()
	{
		socket.close();
	}
}

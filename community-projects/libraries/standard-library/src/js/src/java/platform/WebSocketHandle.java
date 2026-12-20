package java.platform;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public final class WebSocketHandle
{
	private int fd = -1;

	public WebSocketHandle(String address)
	{
		boolean ready = false;
		fd = create();
		if (fd == -1)
			throw new IllegalStateException("Could not create WebSocket");

		try
		{
			appendText(address);

			if (connect(fd) == 0)
				throw new IllegalStateException("Could not connect WebSocket");

			ready = true;
		}
		finally
		{
			if (!ready)
				close();
		}
	}

	public boolean isOpen()
	{
		return fd != -1 && state(fd) == 1;
	}

	public boolean isClosed()
	{
		return fd == -1 || state(fd) == 3;
	}

	public boolean hasError()
	{
		return fd != -1 && error(fd) != 0;
	}

	public int getCloseCode()
	{
		return fd == -1 ? 0 : closeCode(fd);
	}

	public boolean hasMessage()
	{
		return fd != -1 && length(fd) >= 0;
	}

	public String read()
	{
		int size = fd == -1 ? -1 : length(fd);
		if (size < 0)
			return null;

		char[] text = new char[size];
		for (int i = 0; i < size; i++)
			text[i] = (char) charAt(fd, i);

		String message = new String(text);
		remove(fd);
		return message;
	}

	public void write(String message)
	{
		appendText(message);

		if (send(fd) == 0)
			throw new IllegalStateException("Could not send WebSocket message");
	}

	private void appendText(String text)
	{
		for (int i = 0; i < text.length(); i++)
			append(fd, text.charAt(i));
	}

	public void close()
	{
		if (fd == -1)
			return;

		int handle = fd;
		fd = -1;

		try
		{
			close(handle);
		}
		finally
		{
			release(handle);
		}
	}

	@Import("websocket")
	private static native int create();

	@Import("websocket")
	private static native void append(int handle, int character);

	@Import("websocket")
	private static native int connect(int handle);

	@Import("websocket")
	private static native int send(int handle);

	@Import("websocket")
	private static native int state(int handle);

	@Import("websocket")
	private static native int error(int handle);

	@Import("websocket")
	private static native int closeCode(int handle);

	@Import("websocket")
	private static native int length(int handle);

	@Import("websocket")
	private static native int charAt(int handle, int index);

	@Import("websocket")
	private static native void remove(int handle);

	@Import("websocket")
	private static native void close(int handle);

	@Import("websocket")
	private static native void release(int handle);
}

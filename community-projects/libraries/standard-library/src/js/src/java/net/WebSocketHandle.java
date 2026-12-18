package java.net;

/**
 * @author Konloch
 * @date 12/17/2026
 */
final class WebSocketHandle
{
	private int fd = -1;
	private boolean closed, failed;
	private int code;

	void open(String address)
	{
		if (fd != -1 || closed)
			throw new IllegalStateException("WebSocket already used");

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

	boolean isOpen()
	{
		return fd != -1 && state(fd) == 1;
	}

	boolean isClosed()
	{
		return closed || fd != -1 && state(fd) == 3;
	}

	boolean hasError()
	{
		return fd == -1 ? failed : error(fd) != 0;
	}

	int getCloseCode()
	{
		return fd == -1 ? code : closeCode(fd);
	}

	int pending()
	{
		if (fd == -1)
			return -1;

		int size = length(fd);
		if (size < 0 && isClosed())
			close();

		return size;
	}

	String read()
	{
		int size = pending();
		if (size < 0)
			return null;

		char[] text = new char[size];
		for (int i = 0; i < size; i++)
			text[i] = (char) charAt(fd, i);

		String message = new String(text);
		remove(fd);
		return message;
	}

	void write(String message)
	{
		if (message == null)
			throw new NullPointerException("Missing WebSocket message");

		if (!isOpen())
			throw new IllegalStateException("WebSocket is not open");

		appendText(message);

		if (send(fd) == 0)
			throw new IllegalStateException("Could not send WebSocket message");
	}

	private void appendText(String text)
	{
		for (int i = 0; i < text.length(); i++)
			append(fd, text.charAt(i));
	}

	void close()
	{
		closed = true;

		if (fd == -1)
			return;

		failed = hasError();
		code = getCloseCode();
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

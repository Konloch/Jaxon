package java.platform;

import rte.WasmHost;

/**
 * @author Konloch
 * @date 12/24/2026
 */
public final class HttpRequestHandle
{
	private int fd = -1;

	private static long address(byte[] buffer)
	{
		long address = WasmHost.__jaxon_data(buffer);

		if (MAGIC.ptrSize == 4)
			address &= 0xFFFFFFFFL;

		return address;
	}

	public boolean start(String url, byte[] body, int length, int capacity, int timeout)
	{
		if (fd != -1 || url == null || capacity < 0 || timeout <= 0)
			return false;

		if (body == null ? length != 0 : length < 0 || length > body.length)
			return false;

		fd = create(capacity);
		if (fd == -1)
			return false;

		for (int i = 0; i < url.length(); i++)
			append(fd, url.charAt(i));

		if (send(fd, body == null ? 0L : address(body), body == null ? -1 : length, timeout) == 0)
		{
			close();
			return false;
		}

		return true;
	}

	public int poll(byte[] response)
	{
		if (fd == -1 || response == null)
			return -1;

		return poll(fd, address(response), response.length);
	}

	public int length()
	{
		return fd == -1 ? 0 : length(fd);
	}

	public void close()
	{
		if (fd == -1)
			return;

		int handle = fd;
		fd = -1;
		release(handle);
	}

	@Import("jaxonHttp")
	private static native int create(int capacity);

	@Import("jaxonHttp")
	private static native void append(int handle, int character);

	@Import("jaxonHttp")
	private static native int send(int handle, long address, int length, int timeout);

	@Import("jaxonHttp")
	private static native int poll(int handle, long address, int capacity);

	@Import("jaxonHttp")
	private static native int length(int handle);

	@Import("jaxonHttp")
	private static native void release(int handle);
}

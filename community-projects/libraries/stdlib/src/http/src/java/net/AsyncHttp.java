package java.net;

import java.io.Closeable;
import java.platform.HttpRequestHandle;

/**
 * One reusable, nonblocking HTTP request. Poll from the application's update loop.
 * Keep the response buffer available until the request completes or is closed.
 *
 * @author Konloch
 * @date 12/24/2026
 */
public final class AsyncHttp implements Closeable
{
	public static final int PENDING = 0, FAILED = -1;
	private static final int LIMIT = 4 * 1024 * 1024;
	private final HttpRequestHandle handle = new HttpRequestHandle();
	private byte[] response;
	private int status = FAILED, size;

	public boolean get(String url, byte[] response, int timeout)
	{
		return start(url, null, 0, response, timeout);
	}

	public boolean post(String url, byte[] body, int length, byte[] response, int timeout)
	{
		if (body == null)
			throw new NullPointerException("Missing HTTP body");

		if (length < 0 || length > body.length || length > LIMIT)
			throw new IllegalArgumentException("Invalid HTTP body length");

		return start(url, body, length, response, timeout);
	}

	private static void check(String url)
	{
		if (url == null)
			throw new NullPointerException("Missing HTTP URL");

		int first = url.startsWith("https://") ? 8 : url.startsWith("http://") ? 7 : 0;

		if (first == 0 || url.length() <= first || url.length() > 4096)
			throw new IllegalArgumentException("Expected an absolute HTTP URL");

		boolean authority = true;
		for (int i = first; i < url.length(); i++)
		{
			char c = url.charAt(i);

			if (c <= 32 || c >= 127 || c == '\\' || c == '#')
				throw new IllegalArgumentException("Invalid HTTP URL character");

			if (i == first && (c == '/' || c == '?' || c == ':'))
				throw new IllegalArgumentException("Missing HTTP host");

			if (c == '/' || c == '?')
				authority = false;

			if (authority && c == '@')
				throw new IllegalArgumentException("HTTP URL contains credentials");
		}
	}

	private boolean start(String url, byte[] body, int length, byte[] buffer, int timeout)
	{
		if (response != null)
			throw new IllegalStateException("HTTP request pending");

		check(url);

		if (buffer == null)
			throw new NullPointerException("Missing HTTP response buffer");

		if (buffer.length > LIMIT || timeout < 1 || timeout > 120000)
			throw new IllegalArgumentException("Invalid HTTP capacity or timeout");

		size = 0;
		status = FAILED;

		if (!handle.start(url, body, length, buffer.length, timeout))
		{
			handle.close();
			return false;
		}

		response = buffer;
		status = PENDING;
		return true;
	}

	/**
	 * Returns PENDING, FAILED or the HTTP status code, including non-2xx responses.
	 * A completed request keeps its status until close or the next request.
	 */
	public int poll()
	{
		if (response == null)
			return status;

		status = handle.poll(response);

		if (status != PENDING)
		{
			if (status > 0)
				size = handle.length();

			handle.close();
			response = null;
		}

		return status;
	}

	public int length()
	{
		return size;
	}

	@Override
	public void close()
	{
		handle.close();
		response = null;
		status = FAILED;
		size = 0;
	}
}

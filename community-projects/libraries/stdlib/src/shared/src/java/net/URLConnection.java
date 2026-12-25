package java.net;

import java.io.*;
import java.platform.Http;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public abstract class URLConnection
{
	protected final URL url;
	protected boolean connected;
	protected final Http.Headers headers = new Http.Headers();
	private int connectTimeout, readTimeout;

	protected URLConnection(URL url)
	{
		this.url = url;
	}

	public URL getURL()
	{
		return url;
	}

	public int getConnectTimeout()
	{
		return connectTimeout;
	}

	public int getReadTimeout()
	{
		return readTimeout;
	}

	public void setConnectTimeout(int timeout)
	{
		if (timeout < 0)
			throw new IllegalArgumentException("Negative connection timeout");

		connectTimeout = timeout;
	}

	public void setReadTimeout(int timeout)
	{
		if (timeout < 0)
			throw new IllegalArgumentException("Negative read timeout");

		readTimeout = timeout;
	}

	public void setRequestProperty(String key, String value)
	{
		if (connected)
			throw new IllegalStateException("Already connected");

		headers.set(key, value);
	}

	public void addRequestProperty(String key, String value)
	{
		if (connected)
			throw new IllegalStateException("Already connected");

		headers.add(key, value);
	}

	public String getRequestProperty(String key)
	{
		if (connected)
			throw new IllegalStateException("Already connected");

		return headers.get(key);
	}

	public abstract String getHeaderField(String name);
	public abstract void connect() throws IOException;
	public abstract InputStream getInputStream() throws IOException;
}

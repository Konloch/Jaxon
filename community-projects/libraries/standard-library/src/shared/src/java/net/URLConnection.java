package java.net;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public abstract class URLConnection
{
	protected final URL url;
	protected boolean connected;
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

	public abstract void connect() throws IOException;
	public abstract InputStream getInputStream() throws IOException;
}

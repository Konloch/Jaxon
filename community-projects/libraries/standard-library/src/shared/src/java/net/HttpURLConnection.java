package java.net;

import java.io.*;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class HttpURLConnection extends URLConnection
{
	public static final int HTTP_OK = 200;
	public static final int HTTP_NOT_MODIFIED = 304;
	private HttpResponse response;
	private String ifNoneMatch;

	protected HttpURLConnection(URL url)
	{
		super(url);
	}

	public void setRequestProperty(String key, String value)
	{
		if (connected)
			throw new IllegalStateException("Already connected");

		if (key == null || value == null)
			throw new NullPointerException();

		if (!HttpResponse.matches(key, "if-none-match"))
			throw new UnsupportedOperationException("Unsupported request header: " + key);

		for (int i = 0; i < value.length(); i++)
			if (value.charAt(i) < 32 || value.charAt(i) > 126)
				throw new IllegalArgumentException("Invalid request header");

		ifNoneMatch = value;
	}

	public String getHeaderField(String name)
	{
		if (name == null || !HttpResponse.matches(name, "etag"))
			return null;

		try
		{
			connect();
			return response.getETag();
		}
		catch (IOException ignored)
		{
			return null;
		}
	}

	public void connect() throws IOException
	{
		if (!connected)
		{
			response = Platform.http().open(url, getConnectTimeout(), getReadTimeout(), ifNoneMatch);
			connected = true;
		}
	}

	public int getResponseCode() throws IOException
	{
		connect();
		return response.getResponseCode();
	}

	public InputStream getInputStream() throws IOException
	{
		int status = getResponseCode();
		if (status >= 400)
			throw new IOException("HTTP " + status);

		return response;
	}

	public InputStream getErrorStream()
	{
		return response != null && response.getResponseCode() >= 400 ? response : null;
	}

	public void disconnect()
	{
		if (response != null)
		{
			try
			{
				response.close();
			}
			catch (IOException ignored) {}
			response = null;
			connected = false;
		}
	}
}

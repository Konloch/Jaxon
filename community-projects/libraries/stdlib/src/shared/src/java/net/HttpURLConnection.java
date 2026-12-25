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

	protected HttpURLConnection(URL url)
	{
		super(url);
	}

	@Override
	public String getHeaderField(String name)
	{
		if (name == null)
			return null;

		try
		{
			connect();
			return response.getHeaderField(name);
		}
		catch (IOException ignored)
		{
			return null;
		}
	}

	private static URL redirect(URL base, String location) throws IOException
	{
		if (location.startsWith("http://") || location.startsWith("https://"))
			return new URL(location);

		if (location.startsWith("//"))
			return new URL(base.getProtocol() + ":" + location);

		String origin = base.getProtocol() + "://" + base.getHost();
		if (base.getPort() >= 0)
			origin += ":" + base.getPort();

		if (location.startsWith("/"))
			return new URL(origin + location);

		String path = base.getFile();
		int query = path.indexOf('?');
		if (query >= 0)
			path = path.substring(0, query);

		if (location.startsWith("?"))
			return new URL(origin + path + location);

		int slash = path.lastIndexOf('/');
		return new URL(origin + (slash < 0 ? "/" : path.substring(0, slash + 1)) + location);
	}

	@Override
	public void connect() throws IOException
	{
		if (connected)
			return;

		URL current = url;
		Http.Headers fields = headers;
		for (int redirects = 0; ; redirects++)
		{
			HttpResponse result = Platform.http().open(current, getConnectTimeout(), getReadTimeout(), fields);
			int status = result.getResponseCode();
			String location = result.getHeaderField("Location");

			if (location == null || location.length() == 0 || status != 301 && status != 302 && status != 303 && status != 307 && status != 308)
			{
				response = result;
				connected = true;
				return;
			}

			result.close();

			if (redirects >= 8)
				throw new IOException("Too many HTTP redirects");

			URL next = redirect(current, location);
			if (current.getProtocol().equals("https") && !next.getProtocol().equals("https"))
				throw new IOException("Insecure HTTP redirect");

			// A custom field can contain credentials even when its name is unknown.
			if (!current.getProtocol().equals(next.getProtocol()) || !current.getHost().equals(next.getHost()) || current.getPort() != next.getPort())
				fields = new Http.Headers();

			current = next;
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

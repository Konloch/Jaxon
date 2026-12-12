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
	private HttpResponse response;

	protected HttpURLConnection(URL url)
	{
		super(url);
	}

	public void connect() throws IOException
	{
		if (!connected)
		{
			response = Platform.http().open(url, getConnectTimeout(), getReadTimeout());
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

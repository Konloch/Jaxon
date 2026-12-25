package java.net;

import java.io.*;
import javax.net.ssl.HttpsURLConnection;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class URL
{
	private final String spec, protocol, host, file;
	private final int port;

	public URL(String spec) throws MalformedURLException
	{
		this.spec = spec;
		int start = spec.indexOf("://");
		if (start < 0)
			throw new MalformedURLException("Missing URL scheme");

		protocol = spec.substring(0, start);
		if (!protocol.equals("http") && !protocol.equals("https"))
			throw new MalformedURLException("Unsupported URL scheme");

		for (int i = 0; i < spec.length(); i++)
			if (spec.charAt(i) <= ' ' || spec.charAt(i) == '\\')
				throw new MalformedURLException("Invalid URL character");

		start += 3;
		int end = start;
		while (end < spec.length() && spec.charAt(end) != '/' && spec.charAt(end) != '?' && spec.charAt(end) != '#')
			end++;

		String authority = spec.substring(start, end);
		int colon = authority.indexOf(':');
		if (authority.startsWith("["))
		{
			int bracket = authority.indexOf(']');
			if (bracket < 2 || (bracket + 1 < authority.length() && authority.charAt(bracket + 1) != ':'))
				throw new MalformedURLException("Invalid IPv6 host");

			colon = bracket + 1 == authority.length() ? -1 : bracket + 1;
		}

		host = colon < 0 ? authority : authority.substring(0, colon);
		if (host.length() == 0 || host.indexOf('@') >= 0)
			throw new MalformedURLException("Invalid URL host");

		int value = -1;
		if (colon >= 0)
		{
			value = 0;
			if (colon + 1 == authority.length())
				throw new MalformedURLException("Missing port");

			for (int i = colon + 1; i < authority.length(); i++)
			{
				int digit = authority.charAt(i) - '0';
				value = value * 10 + digit;
				if (digit < 0 || digit > 9 || value > 65535)
					throw new MalformedURLException("Invalid port");
			}
		}

		port = value;
		int fragment = spec.indexOf('#');
		file = spec.substring(end, fragment < 0 ? spec.length() : fragment);
	}

	public String getProtocol()
	{
		return protocol;
	}

	public String getHost()
	{
		return host;
	}

	public int getPort()
	{
		return port;
	}

	public String getFile()
	{
		return file;
	}

	public String toString()
	{
		return spec;
	}

	public URLConnection openConnection() throws IOException
	{
		if (protocol.equals("https"))
			return new HttpsURLConnection(this);

		return new HttpURLConnection(this);
	}

	public InputStream openStream() throws IOException
	{
		HttpURLConnection connection = (HttpURLConnection) openConnection();
		try
		{
			return connection.getInputStream();
		}
		catch (IOException failure)
		{
			connection.disconnect();
			throw failure;
		}
	}
}

package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public abstract class HttpResponse extends InputStream
{
	private Http.Headers headers;

	public abstract int getResponseCode();

	public String getHeaderField(String name)
	{
		return headers == null ? null : headers.get(name);
	}

	protected void header(String line)
	{
		// Proxies, interim responses and redirects can each send a header block.
		if (line.startsWith("HTTP/"))
		{
			headers = new Http.Headers();
			return;
		}

		int colon = line.indexOf(':');
		if (colon <= 0 || headers == null)
			return;

		headers.received(line.substring(0, colon), line.substring(colon + 1).trim());
	}
}

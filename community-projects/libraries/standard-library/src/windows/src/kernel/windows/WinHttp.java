package kernel.windows;

import java.io.IOException;
import java.net.URL;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class WinHttp implements Http
{
	public HttpResponse open(URL url, int connectTimeout, int readTimeout) throws IOException
	{
		Response response = new Response();
		try
		{
			response.open(url, connectTimeout, readTimeout);
			return response;
		}
		catch (IOException e)
		{
			response.close();
			throw e;
		}
	}

	private static class Response extends HttpResponse
	{
		private long session, connection, request;
		private int status;
		private final int[] count = new int[1];
		private final byte[] one = new byte[1];

		void open(URL url, int connectTimeout, int readTimeout) throws IOException
		{
			char[] agent = WinServices.wide("Jaxon");
			session = WinBindings.winHttpOpen(MAGIC.addr(agent[0]), 4, 0, 0, 0);
			if (session == 0 || WinBindings.winHttpSetTimeouts(session, connectTimeout, connectTimeout, readTimeout, readTimeout) == 0)
				throw new IOException("Could not open HTTP session");

			boolean secure = url.getProtocol().equals("https");
			int port = url.getPort();
			String file = url.getFile();
			char[] host = WinServices.wide(url.getHost()), path = WinServices.wide(file.startsWith("/") ? file : "/" + file);
			connection = WinBindings.winHttpConnect(session, MAGIC.addr(host[0]), port >= 0 ? port : secure ? 443 : 80, 0);
			if (connection != 0)
				request = WinBindings.winHttpOpenRequest(connection, 0, MAGIC.addr(path[0]), 0, 0, 0, secure ? 0x00800000 : 0);

			if (request == 0 || WinBindings.winHttpSendRequest(request, 0, 0, 0, 0, 0, 0) == 0 || WinBindings.winHttpReceiveResponse(request, 0) == 0)
				throw new IOException("HTTP request failed for " + url.toString());

			int[] size = new int[1];
			size[0] = 4;
			if (WinBindings.winHttpQueryHeaders(request, 0x20000013, 0, MAGIC.addr(count[0]), MAGIC.addr(size[0]), 0) == 0)
				throw new IOException("Could not read HTTP response status");

			status = count[0];
		}

		public int getResponseCode()
		{
			return status;
		}

		public int read() throws IOException
		{
			return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
		}

		public int read(byte[] data, int offset, int length) throws IOException
		{
			if (offset < 0 || length < 0 || offset > data.length - length)
				throw new IndexOutOfBoundsException("Invalid buffer range");

			if (length == 0)
				return 0;

			if (request == 0 || WinBindings.winHttpReadData(request, MAGIC.addr(data[offset]), length, MAGIC.addr(count[0])) == 0)
				throw new IOException("Cannot read HTTP response");

			return count[0] == 0 ? -1 : count[0];
		}

		public void close()
		{
			if (request != 0)
				WinBindings.winHttpCloseHandle(request);
			if (connection != 0)
				WinBindings.winHttpCloseHandle(connection);
			if (session != 0)
				WinBindings.winHttpCloseHandle(session);

			request = connection = session = 0;
		}
	}
}

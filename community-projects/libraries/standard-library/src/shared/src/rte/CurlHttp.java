package rte;

import java.io.*;
import java.net.URL;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class CurlHttp implements Http
{
	private static final int URL_OPTION = 10002, ERRORBUFFER = 10010, WRITEFUNCTION = 20011, USERAGENT = 10018;
	private static final int HTTPHEADER = 10023, HEADERDATA = 10029, HEADERFUNCTION = 20079;
	private static final int LOW_SPEED_LIMIT = 19, LOW_SPEED_TIME = 20, FOLLOWLOCATION = 52, MAXREDIRS = 68;
	private static final int NOSIGNAL = 99, CONNECTTIMEOUT_MS = 156, PROTOCOLS = 181, REDIR_PROTOCOLS = 182;
	private static final int HTTP = 1, HTTPS = 2, RESPONSE_CODE = 0x200002, DONE = 1, PAUSE = 0x10000001;
	private final String library;
	private Bindings curl;

	public CurlHttp(String library)
	{
		this.library = library;
	}

	@Override
	public HttpResponse open(URL url, int connectTimeout, int readTimeout) throws IOException
	{
		return open(url, connectTimeout, readTimeout, null);
	}

	@Override
	public HttpResponse open(URL url, int connectTimeout, int readTimeout, String ifNoneMatch) throws IOException
	{
		if (curl == null)
			curl = new Bindings(library);

		Response response = new Response(curl);

		try
		{
			response.open(url, connectTimeout, readTimeout, ifNoneMatch);
			return response;
		}
		catch (IOException e)
		{
			response.close();
			throw e;
		}
	}

	private static class Bindings
	{
		NativeFunction init, option, info, pause, cleanup;
		NativeFunction appendHeader, freeHeaders;
		NativeFunction multiInit, add, perform, waitForData, message, remove, multiCleanup;
		long idle;

		Bindings(String name) throws IOException
		{
			NativeLibrary library = NativeLibrary.load(name);

			try
			{
				init = library.function("curl_easy_init");
				option = library.function("curl_easy_setopt");
				info = library.function("curl_easy_getinfo");
				pause = library.function("curl_easy_pause");
				cleanup = library.function("curl_easy_cleanup");
				appendHeader = library.function("curl_slist_append");
				freeHeaders = library.function("curl_slist_free_all");
				multiInit = library.function("curl_multi_init");
				add = library.function("curl_multi_add_handle");
				perform = library.function("curl_multi_perform");
				waitForData = library.function("curl_multi_wait");
				message = library.function("curl_multi_info_read");
				remove = library.function("curl_multi_remove_handle");
				multiCleanup = library.function("curl_multi_cleanup");

				if ((int) library.function("curl_global_init").call(3) != 0)
					throw new IOException("Could not initialize libcurl");
			}
			catch (IOException e)
			{
				library.close();
				throw e;
			}
		}

		long acquire() throws IOException
		{
			long multi = idle;
			idle = 0;
			return multi == 0 ? multiInit.call() : multi;
		}

		void release(long multi) throws IOException
		{
			// Retain one connection cache for the next package file.
			if (idle == 0)
				idle = multi;
			else
				multiCleanup.call(multi);
		}
	}

	private static class Writer extends NativeCallback
	{
		final byte[] buffer = new byte[32768];
		int count;
		boolean paused;
		String etag;

		private void header(long data, int length)
		{
			if (length < 5)
				return;

			int first = NativeMemory.readByte(data);
			if (first != 'H' && first != 'E' && first != 'e')
				return;

			// Trailers can arrive while the response body is still buffered.
			char[] line = new char[Math.min(length, 520)];
			for (int i = 0; i < 5; i++)
				line[i] = (char) (NativeMemory.readByte(data + i) & 255);

			String prefix = new String(line, 0, 5);
			if (prefix.equals("HTTP/"))
				etag = null;
			else if (HttpResponse.matches(prefix, "etag:") && length <= line.length)
			{
				for (int i = 5; i < length; i++)
					line[i] = (char) (NativeMemory.readByte(data + i) & 255);

				int start = 5;
				while (start < length && line[start] <= ' ')
					start++;

				while (length > start && line[length - 1] <= ' ')
					length--;

				etag = new String(line, start, length - start);
			}
		}

		@Override
		public long invoke(long data, long size, long length, long user)
		{
			if (user == 1)
			{
				header(data, (int) length);
				return length;
			}

			if (size != 1 || length < 0 || length > buffer.length)
				return 0;

			if (length > buffer.length - count)
			{
				// libcurl will deliver this entire block again on resume.
				paused = true;
				return (long) PAUSE;
			}

			for (int i = 0; i < (int) length; i++)
				buffer[count++] = NativeMemory.readByte(data + i);

			return length;
		}
	}

	private static class Response extends HttpResponse
	{
		private final Bindings curl;
		private final Writer writer = new Writer();
		private final byte[] error = new byte[256];
		private final int[] result = new int[2];
		private long easy, multi, headers;
		private boolean added, done;
		private int status, position;

		Response(Bindings curl)
		{
			this.curl = curl;
		}

		private void check(int code) throws IOException
		{
			if (code == 0)
				return;

			int length = 0;
			while (length < error.length && error[length] != 0)
				length++;

			if (length > 0)
				throw new IOException("libcurl: " + new String(error, 0, length));

			throw new IOException("libcurl error " + code);
		}

		private void option(int key, long value) throws IOException
		{
			check((int) curl.option.call(easy, key, value));
		}

		void open(URL url, int connectTimeout, int readTimeout, String ifNoneMatch) throws IOException
		{
			easy = curl.init.call();
			multi = curl.acquire();
			if (easy == 0 || multi == 0)
				throw new IOException("Could not open HTTP session");

			byte[] address = (url.toString() + (char) 0).toByteArray();
			byte[] agent = ("Jaxon" + (char) 0).toByteArray();
			option(ERRORBUFFER, MAGIC.addr(error[0]));
			option(URL_OPTION, MAGIC.addr(address[0]));
			option(USERAGENT, MAGIC.addr(agent[0]));
			option(WRITEFUNCTION, NativeCallback.address());
			option(HEADERFUNCTION, NativeCallback.address());
			option(HEADERDATA, 1);

			if (ifNoneMatch != null)
			{
				byte[] header = ("If-None-Match: " + ifNoneMatch + (char) 0).toByteArray();
				headers = curl.appendHeader.call(0, MAGIC.addr(header[0]));

				if (headers == 0)
					throw new IOException("Cannot allocate HTTP request header");

				option(HTTPHEADER, headers);
			}

			option(NOSIGNAL, 1);
			option(PROTOCOLS, HTTP | HTTPS);
			option(REDIR_PROTOCOLS, url.getProtocol().equals("https") ? HTTPS : HTTP | HTTPS);
			option(FOLLOWLOCATION, 1);
			option(MAXREDIRS, 8);

			if (connectTimeout > 0)
				option(CONNECTTIMEOUT_MS, connectTimeout);

			if (readTimeout > 0)
			{
				option(LOW_SPEED_LIMIT, 1);
				option(LOW_SPEED_TIME, (readTimeout - 1) / 1000 + 1);
			}

			if ((int) curl.add.call(multi, easy) != 0)
				throw new IOException("Could not start HTTP transfer");

			added = true;
			fill();
			check((int) curl.info.call(easy, RESPONSE_CODE, MAGIC.addr(result[0])));
			status = result[0];
			if (status < 100 || status > 599)
				throw new IOException("Invalid HTTP response");
		}

		private void fill() throws IOException
		{
			position = 0;
			writer.count = 0;

			if (writer.paused)
			{
				writer.paused = false;
				check((int) curl.pause.call(writer, easy, 0, 0, 0, 0, 0));
			}

			while (writer.count == 0 && !done)
			{
				int code = (int) curl.perform.call(writer, multi, MAGIC.addr(result[0]), 0, 0, 0, 0);
				if (code != 0)
					throw new IOException("Could not perform HTTP transfer: " + code);

				if (result[0] == 0)
				{
					done = true;
					long message = curl.message.call(multi, MAGIC.addr(result[0]));
					if (message == 0 || NativeMemory.readInt(message) != DONE)
						throw new IOException("Missing HTTP transfer result");

					// CURLMsg stores the result after the message type and easy handle.
					check(NativeMemory.readInt(message + 2 * MAGIC.ptrSize));
				}
				else if (writer.count == 0 && (int) curl.waitForData.call(multi, 0, 0, 1000, MAGIC.addr(result[0])) != 0)
					throw new IOException("Could not wait for HTTP data");
			}
		}

		@Override
		public String getETag()
		{
			return writer.etag;
		}

		@Override
		public int getResponseCode()
		{
			return status;
		}

		private boolean ready() throws IOException
		{
			if (easy == 0)
				throw new IOException("HTTP response is closed");

			if (position == writer.count && !done)
				fill();

			return position < writer.count;
		}

		@Override
		public int read() throws IOException
		{
			return ready() ? writer.buffer[position++] & 255 : -1;
		}

		@Override
		public int read(byte[] data, int offset, int length) throws IOException
		{
			if (data == null)
				throw new NullPointerException("Buffer is null");

			if (offset < 0 || length < 0 || offset > data.length - length)
				throw new IndexOutOfBoundsException("Invalid buffer range");

			if (length == 0)
				return 0;

			if (!ready())
				return -1;

			int count = Math.min(length, writer.count - position);
			Arrays.copy(writer.buffer, position, data, offset, count);
			position += count;
			return count;
		}

		@Override
		public void close() throws IOException
		{
			if (added)
			{
				curl.remove.call(multi, easy);
				added = false;
			}

			if (easy != 0)
			{
				curl.cleanup.call(easy);
				easy = 0;
			}

			if (headers != 0)
			{
				curl.freeHeaders.call(headers);
				headers = 0;
			}

			if (multi != 0)
			{
				curl.release(multi);
				multi = 0;
			}
		}
	}
}

package java.platform;

import kernel.android.Android;
import kernel.linux.Linux;

/**
 * @author Konloch
 * @date 12/24/2026
 */
public final class HttpRequestHandle
{
	private static final int PTHREAD_CREATE = 3, PTHREAD_DETACH = 4, EXECUTION_BIAS = 0x02000000;
	private static final int MMAP = 222, MUNMAP = 215, READ_WRITE = 3, PRIVATE_ANONYMOUS = 34;
	private static final int ATTACH = 4, DETACH = 5;

	// JavaVM and JNIEnv use different function tables. The A variants take a jvalue array.
	private static final int FIND_CLASS = 6, EXCEPTION_CLEAR = 17, NEW_OBJECT = 30, GET_METHOD = 33;
	private static final int CALL_OBJECT = 36, CALL_INT = 51, CALL_VOID = 63, NEW_STRING = 167;
	private static final int NEW_BYTES = 176, GET_BYTES = 200, SET_BYTES = 208, EXCEPTION_CHECK = 228;

	// A detached request owns its arguments and reply even if the caller closes it mid-transfer.
	private static final int VM = 16, ENV = 24, SIZE = 32, CAPACITY = 36, LENGTH = 40, TIMEOUT = 44;
	private static final int STATUS = 48, RECEIVED = 52, ARGS = 64, NAME = 96, SIGNATURE = 144;
	private static final int URL = 224, DATA = URL + 4097, CANCELLED = -2;
	private long request, deadline;
	private int length;

	public boolean start(String url, byte[] body, int length, int capacity, int timeout)
	{
		if (request != 0 || url == null || url.length() > 4096 || capacity < 0 || capacity > 4194304 ||
				length < 0 || length > 4194304 || length > (body == null ? 0 : body.length) || timeout <= 0)
			return false;

		long vm = 0;
		Android.lock();

		try
		{
			long state = Android.state();

			if (MAGIC.rMem64(state + 32) == 0)
				vm = MAGIC.rMem64(MAGIC.rMem64(state) + 8);
		}
		finally
		{
			Android.unlock();
		}

		if (vm == 0)
			return false;

		int size = DATA + Math.max(capacity, length);
		long data = Linux.syscall(MMAP, 0, size, READ_WRITE, PRIVATE_ANONYMOUS, -1, 0);

		if (data <= 0)
			return false;

		long unit = MAGIC.cast2Ref(MAGIC.clssDesc("HttpRequestHandle"));
		long method = MAGIC.rMem64(unit + MAGIC.mthdOff("HttpRequestHandle", "worker"));
		MAGIC.wMem64(data, unit);
		MAGIC.wMem64(data + 8, Android.state() - 4096);
		MAGIC.wMem64(data + VM, vm);
		MAGIC.wMem32(data + SIZE, size);
		MAGIC.wMem32(data + CAPACITY, capacity);
		MAGIC.wMem32(data + LENGTH, body == null ? -1 : length);
		MAGIC.wMem32(data + TIMEOUT, timeout);
		ascii(data + URL, url);

		for (int i = 0; i < length; i++)
			MAGIC.wMem8(data + DATA + i, body[i]);

		long thread = 0;
		if ((int) Android.call(Android.slot(PTHREAD_CREATE), MAGIC.addr(thread), 0, method + MAGIC.getCodeOff() + EXECUTION_BIAS, data, 0, 0) != 0)
		{
			release(data);
			return false;
		}

		Android.call(Android.slot(PTHREAD_DETACH), thread, 0, 0, 0, 0, 0);
		request = data;
		deadline = System.nanoTime() + timeout * 1000000L;
		this.length = 0;
		return true;
	}

	public int poll(byte[] response)
	{
		if (request == 0)
			return -1;

		int status = status(request);

		if (status == 0 && System.nanoTime() - deadline >= 0)
		{
			close();
			return -1;
		}

		if (status <= 0)
			return status;

		int count = MAGIC.rMem32(request + RECEIVED);

		if (response == null || count > response.length)
			return -1;

		for (int i = 0; i < count; i++)
			response[i] = MAGIC.rMem8(request + DATA + i);

		length = count;
		return status;
	}

	public int length()
	{
		return length;
	}

	public void close()
	{
		if (request == 0)
			return;

		// The last side to finish unmaps the transfer buffer.
		Android.lock();
		int status = MAGIC.rMem32(request + STATUS);
		MAGIC.wMem32(request + STATUS, CANCELLED);
		Android.unlock();

		if (status != 0)
			release(request);

		request = 0;
		length = 0;
	}

	private static int status(long data)
	{
		Android.lock();
		int status = MAGIC.rMem32(data + STATUS);
		Android.unlock();
		return status;
	}

	private static void release(long data)
	{
		Linux.syscall(MUNMAP, data, MAGIC.rMem32(data + SIZE), 0, 0, 0, 0);
	}

	@NoInline
	private static long worker()
	{
		long data = 0;

		MAGIC.inline32(0xA9BF53F3, 0xA9BF5BF5); //save x19 to x22
		MAGIC.inline32(0xF81F83A0); //stur x0,[x29,#-8]
		MAGIC.inline32(0xA9405413); //ldp x19,x21,[x0]

		run(data);

		MAGIC.inline32(0xA8C15BF5, 0xA8C153F3);
		return 0;
	}

	// Do not allocate from the SJC heap or touch the application's exception stack here.
	private static void run(long data)
	{
		long vm = MAGIC.rMem64(data + VM);
		int result = -1;

		if ((int) invoke(vm, ATTACH, data + ENV, 0, 0, 0) == 0)
		{
			long env = MAGIC.rMem64(data + ENV);

			if (status(data) != CANCELLED)
				result = open(data, env);

			failed(env);
			invoke(vm, DETACH, 0, 0, 0, 0);
		}

		Android.lock();
		boolean cancelled = MAGIC.rMem32(data + STATUS) == CANCELLED;
		MAGIC.wMem32(data + STATUS, result);
		Android.unlock();

		if (cancelled)
			release(data);
	}

	private static long invoke(long table, int index, long a, long b, long c, long d)
	{
		long address = MAGIC.rMem64(MAGIC.rMem64(table) + index * 8);
		return Android.call(address, table, a, b, c, d, 0);
	}

	private static boolean failed(long env)
	{
		if ((invoke(env, EXCEPTION_CHECK, 0, 0, 0, 0) & 255) == 0)
			return false;

		invoke(env, EXCEPTION_CLEAR, 0, 0, 0, 0);
		return true;
	}

	private static long ascii(long address, String value)
	{
		for (int i = 0; i < value.length(); i++)
			MAGIC.wMem8(address + i, (byte) value.charAt(i));

		MAGIC.wMem8(address + value.length(), (byte) 0);
		return address;
	}

	private static long type(long data, long env, String name)
	{
		long result = invoke(env, FIND_CLASS, ascii(data + NAME, name), 0, 0, 0);
		return failed(env) ? 0 : result;
	}

	private static long method(long data, long env, long type, String name, String signature)
	{
		long result = invoke(env, GET_METHOD, type, ascii(data + NAME, name), ascii(data + SIGNATURE, signature), 0);
		return failed(env) ? 0 : result;
	}

	private static long object(long data, long env, long type, long target, String name, String signature)
	{
		long id = method(data, env, type, name, signature);

		if (id == 0)
			return 0;

		long result = invoke(env, CALL_OBJECT, target, id, 0, 0);
		return failed(env) ? 0 : result;
	}

	private static boolean call(long data, long env, long type, long target, String name, String signature, long first, long second)
	{
		long id = method(data, env, type, name, signature);

		if (id == 0)
			return false;

		MAGIC.wMem64(data + ARGS, first);
		MAGIC.wMem64(data + ARGS + 8, second);
		invoke(env, CALL_VOID, target, id, data + ARGS, 0);
		return !failed(env);
	}

	private static long text(long data, long env, String value)
	{
		long result = invoke(env, NEW_STRING, ascii(data + NAME, value), 0, 0, 0);
		return failed(env) ? 0 : result;
	}

	private static int open(long data, long env)
	{
		long url = type(data, env, "java/net/URL");
		long http = type(data, env, "java/net/HttpURLConnection");

		if (url == 0 || http == 0)
			return -1;

		long constructor = method(data, env, url, "<init>", "(Ljava/lang/String;)V");
		long address = invoke(env, NEW_STRING, data + URL, 0, 0, 0);

		if (failed(env) || address == 0 || constructor == 0)
			return -1;

		MAGIC.wMem64(data + ARGS, address);
		long source = invoke(env, NEW_OBJECT, url, constructor, data + ARGS, 0);

		if (failed(env) || source == 0)
			return -1;

		long connection = object(data, env, url, source, "openConnection", "()Ljava/net/URLConnection;");

		if (connection == 0)
			return -1;

		int status = transfer(data, env, http, connection);
		call(data, env, http, connection, "disconnect", "()V", 0, 0);
		return status;
	}

	private static int transfer(long data, long env, long http, long connection)
	{
		int timeout = MAGIC.rMem32(data + TIMEOUT);

		if (!call(data, env, http, connection, "setConnectTimeout", "(I)V", timeout, 0)
				|| !call(data, env, http, connection, "setReadTimeout", "(I)V", timeout, 0)
				|| !call(data, env, http, connection, "setUseCaches", "(Z)V", 0, 0)
				|| !call(data, env, http, connection, "setInstanceFollowRedirects", "(Z)V", 0, 0))
			return -1;

		int length = MAGIC.rMem32(data + LENGTH);

		if (length >= 0 && !write(data, env, http, connection, length))
			return -1;

		long id = method(data, env, http, "getResponseCode", "()I");

		if (id == 0 || status(data) == CANCELLED)
			return -1;

		int code = (int) invoke(env, CALL_INT, connection, id, 0, 0);

		if (failed(env) || code < 100 || code > 599 || code >= 300 && code < 400)
			return -1;

		long input = type(data, env, "java/io/InputStream");

		if (input == 0)
			return -1;

		long stream = object(data, env, http, connection, code >= 400 ? "getErrorStream" : "getInputStream", "()Ljava/io/InputStream;");

		if (stream == 0)
			return code >= 400 ? code : -1;

		boolean complete = read(data, env, input, stream);
		call(data, env, input, stream, "close", "()V", 0, 0);
		return complete ? code : -1;
	}

	private static boolean write(long data, long env, long http, long connection, int length)
	{
		long key = text(data, env, "Content-Type");
		long value = text(data, env, "application/octet-stream");
		long post = text(data, env, "POST");
		long output = type(data, env, "java/io/OutputStream");

		if (key == 0 || value == 0 || post == 0 || output == 0)
			return false;

		if (!call(data, env, http, connection, "setDoOutput", "(Z)V", 1, 0)
				|| !call(data, env, http, connection, "setRequestMethod", "(Ljava/lang/String;)V", post, 0)
				|| !call(data, env, http, connection, "setRequestProperty", "(Ljava/lang/String;Ljava/lang/String;)V", key, value)
				|| !call(data, env, http, connection, "setFixedLengthStreamingMode", "(I)V", length, 0))
			return false;

		long bytes = invoke(env, NEW_BYTES, length, 0, 0, 0);

		if (failed(env) || bytes == 0)
			return false;

		if (length != 0)
		{
			invoke(env, SET_BYTES, bytes, 0, length, data + DATA);

			if (failed(env))
				return false;
		}

		long stream = object(data, env, http, connection, "getOutputStream", "()Ljava/io/OutputStream;");

		if (stream == 0)
			return false;

		boolean complete = call(data, env, output, stream, "write", "([B)V", bytes, 0);
		return call(data, env, output, stream, "close", "()V", 0, 0) && complete;
	}

	private static boolean read(long data, long env, long input, long stream)
	{
		long id = method(data, env, input, "read", "([B)I");
		int capacity = MAGIC.rMem32(data + CAPACITY);
		long bytes = invoke(env, NEW_BYTES, Math.min(8192, capacity + 1), 0, 0, 0);

		if (failed(env) || id == 0 || bytes == 0)
			return false;

		MAGIC.wMem64(data + ARGS, bytes);

		int count = 0;
		while (status(data) != CANCELLED)
		{
			int size = (int) invoke(env, CALL_INT, stream, id, data + ARGS, 0);

			if (failed(env))
				return false;

			if (size == -1)
			{
				MAGIC.wMem32(data + RECEIVED, count);
				return true;
			}

			if (size <= 0 || size > capacity - count)
				return false;

			invoke(env, GET_BYTES, bytes, 0, size, data + DATA + count);

			if (failed(env))
				return false;

			count += size;
		}

		return false;
	}
}

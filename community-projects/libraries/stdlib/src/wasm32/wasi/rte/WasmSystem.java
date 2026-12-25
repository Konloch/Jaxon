package rte;

import java.io.*;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public final class WasmSystem
{
	private static int[] scratch;
	private static String[] environment;

	@Import("wasi_snapshot_preview1")
	private static native int environ_sizes_get(int count, int size);

	@Import("wasi_snapshot_preview1")
	private static native int environ_get(int pointers, int data);

	@Import("wasi_snapshot_preview1")
	private static native int fd_read(int fd, int buffers, int count, int read);

	@Import("wasi_snapshot_preview1")
	public static native void proc_exit(int status);

	@Import("wasi_snapshot_preview1")
	private static native int args_sizes_get(int count, int size);

	@Import("wasi_snapshot_preview1")
	private static native int args_get(int pointers, int data);

	@Import("wasi_snapshot_preview1")
	private static native int clock_time_get(int clock, long precision, int result);

	@Import("wasi_snapshot_preview1")
	private static native int fd_write(int fd, int buffers, int count, int written);

	private static int data(Object array)
	{
		return MAGIC.cast2Ref(array) + MAGIC.getInstScalarSize("SArray");
	}

	// WASI requires 8-byte alignment for the timestamp and 4-byte alignment for iovecs.
	private static int buffer()
	{
		if (scratch == null)
			scratch = new int[5];

		return (data(scratch) + 7) & ~7;
	}

	public static String[] arguments()
	{
		// Java main receives the arguments after the executable name.
		return strings(false);
	}

	public static String getenv(String name)
	{
		if (name == null)
			throw new NullPointerException();

		if (name.indexOf('=') >= 0)
			return null;

		if (environment == null)
			environment = strings(true);

		for (String entry : environment)
			if (entry.length() > name.length() && entry.charAt(name.length()) == '=' && entry.startsWith(name))
				return entry.substring(name.length() + 1);

		return null;
	}

	private static String[] strings(boolean variables)
	{
		int address = buffer(), first = variables ? 0 : 1;
		int status = variables ? environ_sizes_get(address, address + 4) : args_sizes_get(address, address + 4);
		if (status != 0)
			throw new IllegalStateException("WASI string sizes unavailable");

		int count = MAGIC.rMem32(address), size = MAGIC.rMem32(address + 4);
		if (count < 0 || size < count)
			throw new IllegalStateException("Invalid WASI string sizes");

		if (count <= first)
			return new String[0];

		int[] pointers = new int[count];
		byte[] bytes = new byte[size];
		int base = data(bytes);

		status = variables ? environ_get(data(pointers), base) : args_get(data(pointers), base);
		if (status != 0)
			throw new IllegalStateException("WASI strings unavailable");

		String[] values = new String[count - first];
		for (int i = first; i < count; i++)
		{
			int start = pointers[i] - base;
			if (start < 0 || start >= size)
				throw new IllegalStateException("Invalid WASI string");

			int end = start;
			while (end < size && bytes[end] != 0)
				end++;

			if (end == size)
				throw new IllegalStateException("Unterminated WASI string");

			values[i - first] = new String(bytes, start, end - start);
		}

		return values;
	}

	private static long time(int clock, long precision)
	{
		int address = buffer();
		if (clock_time_get(clock, precision, address) != 0)
			throw new IllegalStateException("WASI clock_time_get failed");

		return MAGIC.rMem64(address);
	}

	public static long currentTimeMillis()
	{
		return time(0, 1000000L) / 1000000L;
	}

	public static long nanoTime()
	{
		return time(1, 1L);
	}

	public static void write(int stream, int value)
	{
		int address = buffer();
		MAGIC.wMem32(address, address + 12);
		MAGIC.wMem32(address + 4, 1);
		MAGIC.wMem8(address + 12, (byte) value);

		if (fd_write(stream, address, 1, address + 8) != 0 || MAGIC.rMem32(address + 8) != 1)
			throw new IllegalStateException("WASI fd_write failed");
	}

	public static final class StandardInput extends InputStream
	{
		private final byte[] single = new byte[1];

		@Override
		public int read() throws IOException
		{
			return read(single, 0, 1) < 0 ? -1 : single[0] & 255;
		}

		@Override
		public int read(byte[] dest, int offset, int length) throws IOException
		{
			if (dest == null)
				throw new NullPointerException();

			if (offset < 0 || length < 0 || offset > dest.length - length)
				throw new IndexOutOfBoundsException();

			if (length == 0)
				return 0;

			int address = buffer();
			MAGIC.wMem32(address, data(dest) + offset);
			MAGIC.wMem32(address + 4, length);

			if (fd_read(0, address, 1, address + 8) != 0)
				throw new IOException("WASI fd_read failed");

			int count = MAGIC.rMem32(address + 8);
			if (count < 0 || count > length)
				throw new IOException("Invalid WASI read count");

			return count == 0 ? -1 : count;
		}
	}
}

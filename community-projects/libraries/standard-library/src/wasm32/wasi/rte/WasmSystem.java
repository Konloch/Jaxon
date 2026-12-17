package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public final class WasmSystem
{
	private static int[] scratch;
	private static int stdoutHigh, stderrHigh;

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
		int address = buffer();
		if (args_sizes_get(address, address + 4) != 0)
			throw new IllegalStateException("WASI args_sizes_get failed");

		int count = MAGIC.rMem32(address), size = MAGIC.rMem32(address + 4);
		if (count < 0 || size < count)
			throw new IllegalStateException("Invalid WASI argument sizes");

		if (count <= 1)
			return new String[0];

		int[] pointers = new int[count];
		byte[] bytes = new byte[size];
		int base = data(bytes);

		if (args_get(data(pointers), base) != 0)
			throw new IllegalStateException("WASI args_get failed");

		// Java main receives the arguments after the executable name.
		String[] args = new String[count - 1];
		for (int i = 1; i < count; i++)
		{
			int start = pointers[i] - base;
			if (start < 0 || start >= size)
				throw new IllegalStateException("Invalid WASI argument");

			int end = start;
			while (end < size && bytes[end] != 0)
				end++;

			if (end == size)
				throw new IllegalStateException("Unterminated WASI argument");

			args[i - 1] = new String(bytes, start, end - start);
		}

		return args;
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

	public static void printChar(int stream, int value)
	{
		int high = stream == 1 ? stdoutHigh : stderrHigh;
		if (high != 0)
		{
			if (stream == 1)
				stdoutHigh = 0;
			else
				stderrHigh = 0;

			if (value >= 0xDC00 && value <= 0xDFFF)
				value = 0x10000 + ((high - 0xD800) << 10) + value - 0xDC00;
			else
				write(stream, 0xFFFD);
		}

		if (value >= 0xD800 && value <= 0xDBFF)
		{
			if (stream == 1)
				stdoutHigh = value;
			else
				stderrHigh = value;

			return;
		}

		if (value < 0 || value > 0x10FFFF || value >= 0xDC00 && value <= 0xDFFF)
			value = 0xFFFD;

		write(stream, value);
	}

	private static void write(int stream, int value)
	{
		int address = buffer(), bytes = address + 12;
		int count = value < 128 ? 1 : value < 2048 ? 2 : value < 65536 ? 3 : 4;
		for (int i = count - 1; i > 0; i--)
		{
			MAGIC.wMem8(bytes + i, (byte) (0x80 | value & 63));
			value >>>= 6;
		}

		int prefix = count == 1 ? 0 : count == 2 ? 0xC0 : count == 3 ? 0xE0 : 0xF0;
		MAGIC.wMem8(bytes, (byte) (prefix | value));

		while (count > 0)
		{
			MAGIC.wMem32(address, bytes);
			MAGIC.wMem32(address + 4, count);

			if (fd_write(stream, address, 1, address + 8) != 0)
				throw new IllegalStateException("WASI fd_write failed");

			int written = MAGIC.rMem32(address + 8);
			if (written <= 0 || written > count)
				throw new IllegalStateException("Invalid WASI write count");

			bytes += written;
			count -= written;
		}
	}
}

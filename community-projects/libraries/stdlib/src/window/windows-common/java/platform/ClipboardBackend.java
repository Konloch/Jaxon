package java.platform;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class ClipboardBackend
{
	private static final int MAX_LENGTH = 16 * 1024 * 1024;

	private static int copy(long address, int limit, char[] text, int offset, int length)
	{
		int count = 0;
		char previous = 0;
		for (int i = 0; i < limit; i++)
		{
			char c = WinClipboard.read(address + i * 2);

			if (c == 0)
				return count;

			if (c != '\n' || previous != '\r')
			{
				if (text != null && count < length)
					text[offset + count] = c == '\r' ? '\n' : c;

				count++;
			}

			previous = c;
		}

		return -1;
	}

	static int read(char[] text, int offset, int length)
	{
		long window = WindowBackend.handle();

		if (window == 0 || !WinClipboard.open(window))
			return -1;

		try
		{
			long memory = WinClipboard.get();

			if (memory == 0)
				return -1;

			long size = WinClipboard.size(memory);

			if (size < 2)
				return -1;

			int limit = size > (MAX_LENGTH + 1) * 2 ? MAX_LENGTH + 1 : (int) size / 2;
			long address = WinClipboard.lock(memory);

			try
			{
				if (address == 0)
					return -1;

				int count = copy(address, limit, null, 0, 0);

				if (count <= 0 || count > length)
					return count;

				return copy(address, limit, text, offset, length);
			}
			finally
			{
				if (address != 0)
					WinClipboard.unlock(memory);
			}
		}
		finally
		{
			CloseClipboard();
		}
	}

	private static int encode(char[] text, int offset, int end, long address, int limit)
	{
		int count = 0;
		for (int i = offset; i < end; i++)
		{
			char c = text[i];

			if (c == 0 || count >= limit)
				return -1;

			if (c == '\r' || c == '\n')
			{
				if (c == '\r' && i + 1 < end && text[i + 1] == '\n')
					i++;

				if (count + 1 >= limit)
					return -1;

				if (address != 0)
					WinClipboard.write(address + count * 2, '\r');

				count++;
				c = '\n';
			}

			if (address != 0)
				WinClipboard.write(address + count * 2, c);

			count++;
		}

		return count;
	}

	private static boolean fill(long memory, char[] text, int offset, int end, int count)
	{
		long address = WinClipboard.lock(memory);

		try
		{
			if (address == 0 || encode(text, offset, end, address, count) != count)
				return false;

			WinClipboard.write(address + count * 2, (char) 0);
			return true;
		}
		finally
		{
			if (address != 0)
				WinClipboard.unlock(memory);
		}
	}

	static boolean write(char[] text, int offset, int length)
	{
		long window = WindowBackend.handle();

		if (window == 0 || length > MAX_LENGTH)
			return false;

		int end = offset + length;
		int count = encode(text, offset, end, 0, MAX_LENGTH);

		if (count < 0)
			return false;

		long memory = WinClipboard.allocate((count + 1) * 2);

		try
		{
			if (memory == 0 || !fill(memory, text, offset, end, count))
				return false;

			if (!WinClipboard.open(window))
				return false;

			try
			{
				if (EmptyClipboard() == 0 || !WinClipboard.set(memory))
					return false;

				// SetClipboardData transferred ownership to Windows.
				memory = 0;
				return true;
			}
			finally
			{
				CloseClipboard();
			}
		}
		finally
		{
			if (memory != 0)
				WinClipboard.free(memory);
		}
	}

	@Import("user32.dll")
	private static native int EmptyClipboard();

	@Import("user32.dll")
	private static native int CloseClipboard();
}

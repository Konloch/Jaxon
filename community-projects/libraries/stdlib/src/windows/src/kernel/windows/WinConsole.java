package kernel.windows;

import java.io.*;
import java.platform.Console;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public final class WinConsole implements Console
{
	private InputStream input;

	@Override
	public void print(int stream, int value)
	{
		Win32.print(stream, value);
	}

	@Override
	public boolean utf16()
	{
		return false;
	}

	@Override
	public InputStream standardInput()
	{
		if (input == null)
			input = new StandardInput();

		return input;
	}

	private static class StandardInput extends InputStream
	{
		private final byte[] one = new byte[1];
		private final int[] count = new int[1];

		public int read() throws IOException
		{
			return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
		}

		public int read(byte[] data, int offset, int length) throws IOException
		{
			if (offset < 0 || length < 0 || offset > data.length - length)
				throw new IndexOutOfBoundsException("Invalid input range");

			if (length == 0)
				return 0;

			int error = WinBindings.readFile(WinBindings.getStdHandle(-10), MAGIC.addr(data[offset]), length, MAGIC.addr(count[0]), 0);
			if (error == 109 || error == 38)
				return -1;

			if (error != 0)
				throw new IOException("Could not read standard input, Windows error " + error);

			return count[0] == 0 ? -1 : count[0];
		}
	}
}

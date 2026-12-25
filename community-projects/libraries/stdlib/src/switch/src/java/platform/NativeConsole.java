package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class NativeConsole implements Console
{
	@Link
	private static native long write(int stream, long address, long length);

	@Override
	public void print(int stream, int value)
	{
		byte data = (byte) value;
		write(stream, MAGIC.addr(data), 1);
	}

	@Override
	public boolean utf16()
	{
		return false;
	}

	@Override
	public InputStream standardInput()
	{
		throw new UnsupportedOperationException("No standard input available");
	}
}

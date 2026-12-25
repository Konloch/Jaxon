package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class NativeConsole implements Console
{
	@Link
	private static native void putchar(int value);

	@Override
	public void print(int stream, int value)
	{
		// PSn00bSDK exposes a single debug output channel.
		putchar(value);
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

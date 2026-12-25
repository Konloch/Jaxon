package rte;

import java.io.InputStream;
import java.platform.Console;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public final class LinConsole implements Console
{
	private InputStream input;

	@Override
	public void print(int stream, int value)
	{
		LinNative.call(LinNative.WRITE, stream, MAGIC.addr(value), 1);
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
			input = new LinFile(0).input();

		return input;
	}
}

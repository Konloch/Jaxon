package rte;

import java.io.InputStream;
import java.platform.Console;
import kernel.macos.Darwin;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public final class MacConsole implements Console
{
	private InputStream input;

	@Override
	public void print(int stream, int value)
	{
		long count;

		do
		{
			count = Darwin.call(Darwin.WRITE, stream, MAGIC.addr(value), 1);
		} while (count < 0 && Darwin.errno() == 4);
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
			input = new MacFile(0).input();

		return input;
	}
}

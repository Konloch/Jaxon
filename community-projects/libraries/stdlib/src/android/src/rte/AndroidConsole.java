package rte;

import java.io.InputStream;
import java.platform.Console;
import kernel.android.Android;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public final class AndroidConsole implements Console
{
	private static final int LOG_WRITE = 8, INFO = 4, ERROR = 6;
	private final byte[] tag = LinuxPath.bytes("Jaxon");
	private final byte[] output = new byte[4001], error = new byte[4001];
	private final int[] lengths = new int[3];
	private InputStream input;

	@Override
	public void print(int stream, int value)
	{
		byte[] line = stream == 2 ? error : output;

		if (value != '\n')
			line[lengths[stream]++] = (byte) value;

		if (value == '\n' || lengths[stream] == line.length - 1)
		{
			line[lengths[stream]] = 0;
			Android.call(Android.slot(LOG_WRITE), stream == 2 ? ERROR : INFO, MAGIC.addr(tag[0]), MAGIC.addr(line[0]), 0, 0, 0);
			lengths[stream] = 0;
		}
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

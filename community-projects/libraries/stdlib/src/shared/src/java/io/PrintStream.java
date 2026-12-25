package java.io;

import java.platform.Platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class PrintStream
{
	private final int stream;
	private char highSurrogate;

	protected PrintStream(int stream)
	{
		this.stream = stream;
	}

	private void flushSurrogate()
	{
		if (highSurrogate == 0)
			return;

		highSurrogate = 0;
		Platform.console().print(stream, '?');
	}

	public void printChar(int c)
	{
		flushSurrogate();
		Platform.console().print(stream, c);
	}

	public void print(char c)
	{
		if (c < 128 || Platform.console().utf16())
		{
			printChar(c);
			return;
		}

		// A surrogate pair can span two calls to print.
		if (c >= 0xD800 && c <= 0xDBFF)
		{
			flushSurrogate();
			highSurrogate = c;
			return;
		}

		int value = c;

		if (c >= 0xDC00 && c <= 0xDFFF)
		{
			if (highSurrogate == 0)
			{
				printChar('?');
				return;
			}

			value = 0x10000 + ((highSurrogate - 0xD800) << 10) + c - 0xDC00;
			highSurrogate = 0;
			printChar(0xF0 | (value >> 18));
			printChar(0x80 | ((value >> 12) & 63));
			printChar(0x80 | ((value >> 6) & 63));
		}
		else if (value < 0x800)
			printChar(0xC0 | (value >> 6));
		else
		{
			printChar(0xE0 | (value >> 12));
			printChar(0x80 | ((value >> 6) & 63));
		}

		printChar(0x80 | (value & 63));
	}

	public void print(boolean value)
	{
		print(value ? "true" : "false");
	}

	public void print(int i)
	{
		if (i < 0)
			printChar(45);
		else
			i = -i;

		// Keep the value negative so Integer.MIN_VALUE fits.
		if (i <= -10)
			print(-(i / 10));

		printChar(48 - i % 10);
	}

	public void print(long value)
	{
		print(String.valueOf(value));
	}

	public void print(float value)
	{
		print(String.valueOf(value));
	}

	public void print(double value)
	{
		print(String.valueOf(value));
	}

	public void printHex(int i)
	{
		for (int p = 0; p < 8; p++)
		{
			int v = (i >>> ((7 - p) << 2)) & 0xF;

			if (v < 10)
				printChar(48 + v); //'0'..'9'
			else
				printChar(55 + v); //'A'..'Z'
		}
	}

	public void printHexByte(int b)
	{
		for (int p = 0; p < 2; p++)
		{
			int v = (b >>> ((1 - p) << 2)) & 0xF;

			if (v < 10)
				printChar(48 + v); //'0'..'9'
			else
				printChar(55 + v); //'A'..'Z'
		}
	}

	public void printHexLong(long l)
	{
		printHex((int) (l >>> 32));
		printHex((int) l);
	}

	public void printBZ(byte[] bzStr)
	{
		for (int i = 0; i < bzStr.length && bzStr[i] != 0; i++)
			printChar(bzStr[i]);
	}

	public void print(char[] value)
	{
		if (value == null)
			throw new NullPointerException();

		for (int i = 0; i < value.length; i++)
			print(value[i]);
	}

	public void print(String s)
	{
		if (s == null)
			s = "null";

		for (int i = 0; i < s.count; i++)
			print(s.value[i]);
	}

	public void print(Object value)
	{
		print(String.valueOf(value));
	}

	public void println()
	{
		print(System.lineSeparator());
	}

	public void println(char c)
	{
		print(c);
		println();
	}

	public void println(boolean value)
	{
		print(value);
		println();
	}

	public void println(int i)
	{
		print(i);
		println();
	}

	public void println(long value)
	{
		print(value);
		println();
	}

	public void println(float value)
	{
		print(value);
		println();
	}

	public void println(double value)
	{
		print(value);
		println();
	}

	public void println(char[] value)
	{
		print(value);
		println();
	}

	public void println(String s)
	{
		print(s);
		println();
	}

	public void println(Object value)
	{
		print(value);
		println();
	}
}

package java.io;

import rte.WasmSystem;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class PrintStream
{
	private final int stream;

	protected PrintStream(int stream)
	{
		this.stream = stream;
	}

	public final void printChar(int value)
	{
		WasmSystem.printChar(stream, value);
	}

	public final void print(char c)
	{
		printChar(c);
	}

	public final void print(int value)
	{
		print(String.valueOf(value));
	}

	public final void print(long value)
	{
		print(String.valueOf(value));
	}

	public final void print(float value)
	{
		print(String.valueOf(value));
	}

	public final void print(double value)
	{
		print(String.valueOf(value));
	}

	public final void print(boolean value)
	{
		print(String.valueOf(value));
	}

	public final void print(char[] value)
	{
		if (value == null)
			throw new NullPointerException();

		for (int i = 0; i < value.length; i++)
			print(value[i]);
	}

	public final void print(String value)
	{
		if (value == null)
			value = "null";

		for (int i = 0; i < value.count; i++)
			print(value.value[i]);
	}

	public final void print(Object value)
	{
		print(String.valueOf(value));
	}

	public final void println()
	{
		printChar(10);
	}

	public final void println(char c)
	{
		print(c);
		println();
	}

	public final void println(int value)
	{
		print(value);
		println();
	}

	public final void println(long value)
	{
		print(value);
		println();
	}

	public final void println(float value)
	{
		print(value);
		println();
	}

	public final void println(double value)
	{
		print(value);
		println();
	}

	public final void println(boolean value)
	{
		print(value);
		println();
	}

	public final void println(char[] value)
	{
		print(value);
		println();
	}

	public final void println(String value)
	{
		print(value);
		println();
	}

	public final void println(Object value)
	{
		print(value);
		println();
	}
}

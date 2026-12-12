package jaxon;

import java.nio.charset.StandardCharsets;
import java.io.*;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class HostPrinter extends TextPrinter
{
	private HostIO host;
	private OutputStream stream;
	private boolean console;

	public HostPrinter(HostIO host, String name)
	{
		this.host = host;
		console = name == null;

		if (!console)
		{
			try
			{
				stream = new BufferedOutputStream(new FileOutputStream(name));
			}
			catch (IOException e)
			{
				host.failed = true;
			}
		}
	}

	public void close()
	{
		if (stream != null)
			try
			{
				stream.close();
			}
			catch (IOException e)
			{
				host.failed = true;
			}
	}

	public void print(int number)
	{
		print(String.valueOf(number));
	}

	public void print(long number)
	{
		print(String.valueOf(number));
	}

	public void print(char c)
	{
		if (c >= 128)
		{
			char[] value = new char[1];
			value[0] = c;
			print(new String(value));
		}
		else if (console)
			Host.printChar(c);
		else if (stream != null)
			try
			{
				stream.write(c);
			}
			catch (IOException e)
			{
				host.failed = true;
			}
	}

	public void print(String s)
	{
		if (console)
			System.out.print(s);
		else if (stream != null)
			try
			{
				stream.write(s.getBytes(StandardCharsets.UTF_8));
			}
			catch (IOException e)
			{
				host.failed = true;
			}
	}

	public void println()
	{
		print('\n');
	}
}

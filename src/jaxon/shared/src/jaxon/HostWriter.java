package jaxon;

import java.io.*;
import sjc.osio.BinWriter;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class HostWriter extends BinWriter
{
	private HostIO host;
	private FileOutputStream stream;
	private int padding;

	public HostWriter(HostIO host)
	{
		this.host = host;
	}

	public boolean open(String file)
	{
		if (host.output != null)
		{
			if (!new File(file).getName().equals(file))
				return false;

			file = new File(host.output, file).getPath();
		}

		try
		{
			stream = new FileOutputStream(file);
			padding = 0;

			return true;
		}
		catch (IOException e)
		{
			return false;
		}
	}

	public void close()
	{
		if (stream == null)
			return;

		try
		{
			try
			{
				if (padding > 0)
				{
					byte[] zeros = new byte[4096];
					while (padding > 0)
					{
						int n = padding > zeros.length ? zeros.length : padding;
						stream.write(zeros, 0, n);
						padding -= n;
					}
				}
			}
			finally
			{
				stream.close();
			}
		}
		catch (IOException e)
		{
			host.failed = true;
		}

		stream = null;
	}

	public boolean write(byte[] bytes, int off, int length)
	{
		try
		{
			stream.write(bytes, off, length);
			padding = padding > length ? padding - length : 0;

			return true;
		}
		catch (IOException e)
		{
			host.failed = true;
			return false;
		}
	}

	public boolean setSize(int addBytes)
	{
		if (addBytes < 0)
			return false;

		padding = addBytes;
		return true;
	}
}

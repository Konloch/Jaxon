package java.io;

import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class StandardInputStream extends InputStream
{
	@Override
	public int read() throws IOException
	{
		return Platform.console().standardInput().read();
	}

	@Override
	public int read(byte[] data, int offset, int length) throws IOException
	{
		return Platform.console().standardInput().read(data, offset, length);
	}
}

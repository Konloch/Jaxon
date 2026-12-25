package rte;

import java.io.*;

/**
 * @author Konloch
 * @since 12/8/2026
 */
abstract class FileHandle
{
	int handle;

	FileHandle(int handle)
	{
		this.handle = handle;
	}

	abstract int readBytes(byte[] buffer, int off, int len) throws IOException;
	abstract int writeBytes(byte[] buffer, int off, int len) throws IOException;
	abstract long seek(long offset, int origin) throws IOException;
	abstract long size() throws IOException;
	abstract void closeHandle(int handle) throws IOException;

	void close() throws IOException
	{
		if (handle != -1)
		{
			int oldHandle = handle;
			handle = -1;
			closeHandle(oldHandle);
		}
	}

	void checkOpen() throws IOException
	{
		if (handle == -1)
			throw new IOException("File is closed");
	}

	void positionWriter(int offset) throws IOException
	{
		boolean positioned = false;
		try
		{
			seek(offset, 0);
			positioned = true;
		}
		finally
		{
			if (!positioned)
				close();
		}
	}

	private static void checkBounds(byte[] buffer, int off, int len)
	{
		if (buffer == null)
			throw new NullPointerException("Buffer is null");
		if (off < 0 || len < 0 || off > buffer.length - len)
			throw new IndexOutOfBoundsException("Invalid buffer range");
	}

	InputStream input()
	{
		return new Input(this);
	}

	OutputStream output()
	{
		return new Output(this);
	}

	void copyFrom(InputStream source) throws IOException
	{
		OutputStream dest = output();
		try
		{
			byte[] buffer = new byte[8192];
			int count;
			while ((count = source.read(buffer)) != -1)
				dest.write(buffer, 0, count);
		}
		finally
		{
			dest.close();
		}
	}

	private static class Input extends InputStream
	{
		private final FileHandle file;
		private byte[] single;

		Input(FileHandle file)
		{
			this.file = file;
		}

		@Override
		public int read() throws IOException
		{
			byte[] buffer = single;

			if (buffer == null)
				single = buffer = new byte[1];

			return read(buffer, 0, 1) == -1 ? -1 : buffer[0] & 255;
		}

		@Override
		public int read(byte[] buffer, int off, int len) throws IOException
		{
			checkBounds(buffer, off, len);
			file.checkOpen();
			if (len == 0)
				return 0;
			int count = file.readBytes(buffer, off, len);
			return count == 0 ? -1 : count;
		}

		@Override
		public long skip(long n) throws IOException
		{
			file.checkOpen();
			long start = file.seek(0, 1);
			return file.seek(n, 1) - start;
		}

		@Override
		public int available() throws IOException
		{
			file.checkOpen();
			long remaining = file.size() - file.seek(0, 1);
			if (remaining <= 0)
				return 0;
			return remaining > 0x7FFFFFFF ? 0x7FFFFFFF : (int) remaining;
		}

		@Override
		public void mark(int readlimit)
		{
		}

		@Override
		public void reset() throws IOException
		{
			throw new IOException("Mark is not supported");
		}

		@Override
		public boolean markSupported()
		{
			return false;
		}

		@Override
		public void close() throws IOException
		{
			file.close();
		}
	}

	private static class Output extends OutputStream
	{
		private final FileHandle file;
		private byte[] single;

		Output(FileHandle file)
		{
			this.file = file;
		}

		@Override
		public void write(int b) throws IOException
		{
			byte[] buffer = single;

			if (buffer == null)
				single = buffer = new byte[1];

			buffer[0] = (byte) b;
			write(buffer, 0, 1);
		}

		@Override
		public void write(byte[] buffer, int off, int len) throws IOException
		{
			checkBounds(buffer, off, len);
			file.checkOpen();
			while (len > 0)
			{
				int count = file.writeBytes(buffer, off, len);
				if (count <= 0)
					throw new IOException("Could not write file");
				off += count;
				len -= count;
			}
		}

		@Override
		public void flush() throws IOException
		{
		}

		@Override
		public void close() throws IOException
		{
			file.close();
		}
	}
}

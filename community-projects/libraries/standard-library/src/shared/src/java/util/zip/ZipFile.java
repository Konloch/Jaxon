package java.util.zip;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class ZipFile implements Closeable
{
	private byte[] data;
	private final ZipEntry[] entries;

	private static int word(byte[] data, int p)
	{
		return (data[p] & 255) | (data[p + 1] & 255) << 8;
	}

	private static int integer(byte[] data, int p)
	{
		return word(data, p) | word(data, p + 2) << 16;
	}

	private static void range(int pos, int length, int limit) throws IOException
	{
		if(pos < 0 || length < 0 || pos > limit - length)
			throw new IOException("Invalid ZIP entry bounds");
	}

	public ZipFile(File file) throws IOException
	{
		data = Files.readAllBytes(file.toPath());
		entries = readDirectory();
	}

	public ZipFile(byte[] data) throws IOException
	{
		this.data = data;
		entries = readDirectory();
	}

	private ZipEntry[] readDirectory() throws IOException
	{
		int end = data.length - 22;
		while(end >= 0 && data.length - end <= 65557 && (integer(data, end) != 0x06054B50 || word(data, end + 20) != data.length - end - 22))
			end--;

		if(end < 0 || data.length - end > 65557 || integer(data, end + 4) != 0 || word(data, end + 8) != word(data, end + 10))
			throw new IOException("Invalid package ZIP directory");

		int directory = integer(data, end + 16);
		int size = integer(data, end + 12);
		range(directory, size, end);
		if(directory + size != end)
			throw new IOException("Invalid ZIP directory size");

		ZipEntry[] entries = new ZipEntry[word(data, end + 10)];

		int pos = directory;
		for (int i = 0; i < entries.length; i++)
		{
			range(pos, 46, end);
			if (integer(data, pos) != 0x02014B50)
				throw new IOException("Invalid central ZIP header");

			int name = word(data, pos + 28);
			int next = 46 + name + word(data, pos + 30) + word(data, pos + 32);
			range(pos, next, end);
			ZipEntry entry = new ZipEntry(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(java.lang.Arrays.clone(data, pos + 46, 0, name))).toString());
			entry.owner = this;
			entry.method = word(data, pos + 10);
			entry.crc = integer(data, pos + 16) & 0xFFFFFFFFL;
			entry.compressed = integer(data, pos + 20);
			entry.size = integer(data, pos + 24);
			int local = integer(data, pos + 42);
			range(local, 30, directory);
			if (integer(data, local) != 0x04034B50 || (word(data, pos + 8) & 1) != 0 || word(data, local + 8) != entry.method)
				throw new IOException("Unsupported ZIP header");

			entry.offset = local + 30 + word(data, local + 26) + word(data, local + 28);
			range(entry.offset, entry.compressed, directory);
			if (entry.size < 0 || (entry.method == 0 && entry.compressed != entry.size))
				throw new IOException("Invalid ZIP entry size");

			entries[i] = entry;
			pos += next;
		}

		if (pos != end)
			throw new IOException("Invalid ZIP directory length");

		return entries;
	}

	private static class Cursor implements Enumeration<ZipEntry>
	{
		ZipEntry[] entries;
		int index;

		public boolean hasMoreElements()
		{
			return index < entries.length;
		}

		public ZipEntry nextElement()
		{
			if (!hasMoreElements())
				throw new NoSuchElementException("End of ZIP directory");

			return entries[index++];
		}
	}

	public Enumeration<? extends ZipEntry> entries()
	{
		if (data == null)
			throw new IllegalStateException("ZIP file closed");

		Cursor cursor = new Cursor();
		cursor.entries = entries;
		return cursor;
	}

	public ZipEntry getEntry(String name)
	{
		if (name == null)
			throw new NullPointerException();

		if (data == null)
			throw new IllegalStateException("ZIP file closed");

		ZipEntry entry = findEntry(name);

		if (entry == null && !name.endsWith("/"))
			return findEntry(name + "/");

		return entry;
	}

	public InputStream getInputStream(ZipEntry entry) throws IOException
	{
		if (entry == null)
			throw new NullPointerException();

		if (data == null)
			throw new IllegalStateException("ZIP file closed");

		if (entry.owner != this)
		{
			entry = findEntry(entry.getName());

			if (entry == null)
				return null;
		}

		return new ByteArrayInputStream(readEntry(entry));
	}

	private ZipEntry findEntry(String name)
	{
		for (ZipEntry entry : entries)
			if (entry.getName().equals(name))
				return entry;

		return null;
	}

	public byte[] readEntry(String name) throws IOException
	{
		ZipEntry entry = findEntry(name);

		if (entry == null)
			throw new IOException("Missing ZIP entry " + name);

		return readEntry(entry);
	}

	private byte[] readEntry(ZipEntry entry) throws IOException
	{
		if (data == null || entry.owner != this)
			throw new IOException("Invalid ZIP entry or closed archive");

		byte[] bytes;
		if (entry.method == 0)
			bytes = java.lang.Arrays.clone(data, entry.offset, 0, entry.size);
		else if (entry.method == 8)
		{
			bytes = new byte[entry.size];
			new Inflate(data, entry.offset, entry.compressed, bytes).unpack();
		}
		else
			throw new IOException("Unsupported ZIP compression");

		CRC32 crc = new CRC32();
		crc.update(bytes, 0, bytes.length);
		if (crc.getValue() != entry.getCrc())
			throw new IOException("Invalid ZIP checksum");

		return bytes;
	}

	public void close()
	{
		data = null;
	}
}

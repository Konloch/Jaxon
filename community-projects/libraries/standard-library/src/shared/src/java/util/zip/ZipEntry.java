package java.util.zip;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class ZipEntry
{
	private final String name;
	int size = -1, compressed = -1;
	int offset, method;
	long crc = -1L;
	ZipFile owner;

	public ZipEntry(String name)
	{
		if (name == null)
			throw new NullPointerException();

		if (name.length() > 65535)
			throw new IllegalArgumentException("ZIP entry name too long");

		this.name = name;
	}

	public String getName()
	{
		return name;
	}

	public boolean isDirectory()
	{
		return name.endsWith("/");
	}

	public long getSize()
	{
		return (long) size;
	}

	public long getCompressedSize()
	{
		return (long) compressed;
	}

	public long getCrc()
	{
		return crc;
	}

	@Override
	public String toString()
	{
		return getName();
	}
}

package java.util.zip;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class ZipEntry
{
	private final String name;
	int size, compressed, offset, crc, method;
	ZipFile owner;

	public ZipEntry(String name)
	{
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
		return crc & 0xFFFFFFFFL;
	}
}

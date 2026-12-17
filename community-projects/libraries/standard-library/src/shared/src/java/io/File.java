package java.io;

import java.platform.FileSystem;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 7/21/2024
 */
public class File
{
	private String path;
	private String key;
	
	public File(String path)
	{
		this.path = normalize(path);
	}

	public File(String parent, String child)
	{
		this(parent == null ? null : new File(parent), child);
	}

	public File(File parent, String child)
	{
		path = normalize(child);
		if (parent == null)
			return;

		String base = parent.path;
		char separator = separator();
		if (base.length() == 0)
			base = separator == '/' ? "/" : "\\";
		if (path.length() == 0)
		{
			path = base;
			return;
		}

		int end = base.length(), start = 0;
		boolean insert;
		if (separator == '\\')
		{
			boolean drive = end == 2 && isDriveLetter(base.charAt(0)) && base.charAt(1) == ':';
			if (path.startsWith("\\\\"))
				start = 2;
			else if (!drive && path.length() > 1 && path.charAt(0) == separator)
				start = 1;
			if (base.charAt(end - 1) == separator)
				end--;
			insert = !drive && start < path.length() && path.charAt(start) != separator;
		}
		else
		{
			if (path.charAt(0) == separator)
				start++;
			insert = base.charAt(end - 1) != separator;
		}
		if (start == path.length())
		{
			path = base.substring(0, end);
			return;
		}
		char[] joined = new char[end + (insert ? 1 : 0) + path.length() - start];
		base.getChars(0, end, joined, 0);
		if (insert)
			joined[end++] = separator;
		path.getChars(start, path.length(), joined, end);
		path = new String(joined);
	}

	private static char separator()
	{
		return Platform.fileSystem().separator();
	}

	private static String normalize(String path)
	{
		if (path == null)
			throw new NullPointerException("Path is null");

		char separator = separator();

		if (separator == '\\' && path.startsWith("\\\\?\\"))
			path = path.startsWith("\\\\?\\UNC\\") ? "\\\\" + path.substring(8) : path.substring(4);

		char[] value = new char[path.length()];
		int count = 0, start = 0;

		if (separator == '\\')
		{
			while (start < path.length() && (path.charAt(start) == '\\' || path.charAt(start) == '/'))
				start++;

			if (start + 1 >= path.length() || !isDriveLetter(path.charAt(start)) || path.charAt(start + 1) != ':')
				start = 0;
		}

		for (int i = start; i < path.length(); i++)
		{
			char c = path.charAt(i);

			if (separator == '\\' && c == '/')
				c = separator;

			if (c == separator && count > 0 && value[count - 1] == separator
					&& !(separator == '\\' && i == 1))
				continue;

			value[count++] = c;
		}

		String result = new String(value, count);

		if (separator == '\\' && count == 3 && value[1] == ':' && value[2] == separator)
			return result;

		if (count > prefixLength(result) && value[count - 1] == separator)
			return new String(value, count - 1);

		return result;
	}

	private static int prefixLength(String path)
	{
		int length = path.length();
		if (length == 0)
			return 0;
		char sep = separator();
		if (path.charAt(0) == sep)
			return sep == '\\' && length > 1 && path.charAt(1) == sep ? 2 : 1;
		if (sep == '\\' && length > 1 && path.charAt(1) == ':' && isDriveLetter(path.charAt(0)))
			return length > 2 && path.charAt(2) == sep ? 3 : 2;
		return 0;
	}

	private static boolean isDriveLetter(char c)
	{
		return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
	}

	public boolean isAbsolute()
	{
		if (separator() == '/')
			return path.startsWith("/");

		return path.startsWith("\\\\") || (path.length() >= 3 && isDriveLetter(path.charAt(0)) && path.charAt(1) == ':' && path.charAt(2) == '\\');
	}

	public java.nio.file.Path toPath()
	{
		return new java.nio.file.Path(this);
	}

	public String getPath()
	{
		return path;
	}

	private String pathKey()
	{
		if (key == null)
		{
			FileSystem system = Platform.fileSystem();
			key = system instanceof FileSystem.PathKeys ? ((FileSystem.PathKeys) system).pathKey(path) : path;
		}

		return key;
	}

	@Override
	public boolean equals(Object other)
	{
		return other instanceof File && pathKey().equals(((File) other).pathKey());
	}

	@Override
	public int hashCode()
	{
		return pathKey().hashCode() ^ 1234321;
	}

	@Override
	public String toString()
	{
		return getPath();
	}

	public String getName()
	{
		int prefix = prefixLength(path);
		int start = path.lastIndexOf(separator()) + 1;
		return path.substring(start < prefix ? prefix : start);
	}

	public String getParent()
	{
		int prefix = prefixLength(path);
		int last = path.lastIndexOf(separator());
		if (last < prefix)
			return prefix > 0 && path.length() > prefix ? path.substring(0, prefix) : null;
		return path.substring(0, last);
	}

	public File getParentFile()
	{
		String parent = getParent();
		return parent == null ? null : new File(parent);
	}

	public boolean exists()
	{
		return Platform.fileSystem().doesExist(path);
	}

	public boolean isFile()
	{
		return Platform.fileSystem().isFile(path);
	}

	public boolean isDirectory()
	{
		return Platform.fileSystem().isDirectory(path);
	}

	public long length()
	{
		return Platform.fileSystem().getSize(path);
	}

	public boolean createNewFile() throws IOException
	{
		return Platform.fileSystem().createFile(path);
	}

	public String[] list()
	{
		return Platform.fileSystem().listDirectory(path);
	}

	public File[] listFiles()
	{
		String[] names = list();
		if (names == null)
			return null;
		File[] files = new File[names.length];
		for (int i = 0; i < names.length; i++)
			files[i] = new File(this, names[i]);
		return files;
	}
	
	public boolean mkdir()
	{
		return Platform.fileSystem().createDirectory(path);
	}

	public boolean mkdirs()
	{
		if (mkdir())
			return true;
		if (exists())
			return false;
		File parent = getParentFile();
		return parent != null && (parent.mkdirs() || parent.isDirectory()) && mkdir();
	}
	
	public boolean delete()
	{
		return Platform.fileSystem().delete(path);
	}
	
	public boolean rename(String newPath)
	{
		newPath = normalize(newPath);
		boolean success = Platform.fileSystem().rename(path, newPath);
		
		if (success)
		{
			path = newPath;
			key = null;
		}
		
		return success;
	}

	public boolean renameTo(File dest)
	{
		if (dest == null)
			throw new NullPointerException("Destination is null");

		return Platform.fileSystem().rename(path, dest.path);
	}
}

package kernel.windows;

import java.io.*;
import java.platform.FileSystem;
import rte.WinFile;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class WinFileSystem implements FileSystem, FileSystem.PathKeys
{
	private final FileSystem.Operations operations;

	public WinFileSystem(FileSystem.Operations operations)
	{
		this.operations = operations;
	}

	@Override
	public FileSystem.Operations operations()
	{
		return operations;
	}

	@Override
	public char separator()
	{
		return '\\';
	}

	@Override
	public String pathKey(String path)
	{
		if (path.length() == 0)
			return path;

		// Use the invariant locale so that the current user's language cannot change a key.
		long source = MAGIC.addr(path.value[0]);
		int size = WinBindings.lcMapStringW(0x7F, 0x100, source, path.length(), 0, 0);

		if (size == 0)
			return path;

		char[] key = new char[size];
		int length = WinBindings.lcMapStringW(0x7F, 0x100, source, path.length(), MAGIC.addr(key[0]), size);
		return length == 0 ? path : new String(key, length);
	}

	@Override
	public boolean isDirectory(String path)
	{
		return WinFile.isDirectory(path);
	}

	@Override
	public boolean isFile(String path)
	{
		return WinFile.isFile(path);
	}
	
	@Override
	public boolean doesExist(String path)
	{
		return WinFile.attributes(path) != -1;
	}
	
	@Override
	public boolean delete(String path)
	{
		return WinFile.delete(path);
	}
	
	@Override
	public boolean createDirectory(String path)
	{
		return Win32.createDirectory(path);
	}

	@Override
	public boolean createFile(String path) throws IOException
	{
		return WinFile.create(path);
	}
	
	@Override
	public boolean rename(String oldPath, String newPath)
	{
		return Win32.rename(oldPath, newPath);
	}
	
	@Override
	public long getSize(String path)
	{
		return WinFile.length(path);
	}
	
	@Override
	public String[] listDirectory(String path)
	{
		return WinFile.list(path);
	}
	
	@Override
	public InputStream read(String path) throws IOException
	{
		return WinFile.openInput(path);
	}

	@Override
	public OutputStream openOutputStream(String path, boolean append) throws IOException
	{
		return WinFile.openOutput(path, append);
	}
	
	@Override
	public void write(String path, int offset, InputStream stream, boolean append) throws IOException
	{
		WinFile.write(path, offset, stream, append);
	}
}

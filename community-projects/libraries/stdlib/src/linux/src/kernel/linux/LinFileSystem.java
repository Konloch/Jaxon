package kernel.linux;

import java.io.*;
import java.platform.FileSystem;
import rte.LinFile;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class LinFileSystem implements FileSystem
{
	private final FileSystem.Operations operations;

	public LinFileSystem(FileSystem.Operations operations)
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
		return '/';
	}

	@Override
	public boolean isDirectory(String path)
	{
		return LinFile.isDirectory(path);
	}

	@Override
	public boolean isFile(String path)
	{
		return LinFile.isFile(path);
	}
	
	@Override
	public boolean doesExist(String path)
	{
		return LinFile.exists(path);
	}
	
	@Override
	public boolean delete(String path)
	{
		return LinFile.delete(path);
	}
	
	@Override
	public boolean createDirectory(String path)
	{
		return LinFile.mkdir(path);
	}

	@Override
	public boolean createFile(String path) throws IOException
	{
		return LinFile.create(path);
	}
	
	@Override
	public boolean rename(String oldPath, String newPath)
	{
		return LinFile.rename(oldPath, newPath);
	}
	
	@Override
	public long getSize(String path)
	{
		return LinFile.length(path);
	}
	
	@Override
	public String[] listDirectory(String path)
	{
		return LinFile.list(path);
	}
	
	@Override
	public InputStream read(String path) throws IOException
	{
		return LinFile.openInput(path);
	}

	@Override
	public OutputStream openOutputStream(String path, boolean append) throws IOException
	{
		return LinFile.openOutput(path, append);
	}
	
	@Override
	public void write(String path, int offset, InputStream stream, boolean append) throws IOException
	{
		LinFile.write(path, offset, stream, append);
	}
}

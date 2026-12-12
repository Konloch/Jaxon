package kernel.linux;

import java.io.*;
import java.net.NativeNetwork;
import rte.LinFile;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class LinSystem extends System
{
	public LinSystem()
	{
		super("Linux", new NativeNetwork());
	}
	
	@Override
	public String[] getCommandLineArgs()
	{
		return LinFile.arguments();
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
	
	@Override
	public void print(int c)
	{
		LinFile.print(c);
	}
}

package kernel.macos;

import java.io.*;
import java.net.NativeNetwork;
import rte.MacFile;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class MacSystem extends System
{
	public MacSystem()
	{
		super("macOS", new NativeNetwork());
	}
	
	@Override
	public String[] getCommandLineArgs()
	{
		return MacFile.arguments();
	}
	
	@Override
	public boolean isDirectory(String path)
	{
		return MacFile.isDirectory(path);
	}

	@Override
	public boolean isFile(String path)
	{
		return MacFile.isFile(path);
	}
	
	@Override
	public boolean doesExist(String path)
	{
		return MacFile.exists(path);
	}
	
	@Override
	public boolean delete(String path)
	{
		return MacFile.delete(path);
	}
	
	@Override
	public boolean createDirectory(String path)
	{
		return MacFile.mkdir(path);
	}

	@Override
	public boolean createFile(String path) throws IOException
	{
		return MacFile.create(path);
	}
	
	@Override
	public boolean rename(String oldPath, String newPath)
	{
		return MacFile.rename(oldPath, newPath);
	}
	
	@Override
	public long getSize(String path)
	{
		return MacFile.length(path);
	}
	
	@Override
	public String[] listDirectory(String path)
	{
		return MacFile.list(path);
	}
	
	@Override
	public InputStream read(String path) throws IOException
	{
		return MacFile.openInput(path);
	}

	@Override
	public OutputStream openOutputStream(String path, boolean append) throws IOException
	{
		return MacFile.openOutput(path, append);
	}
	
	@Override
	public void write(String path, int offset, InputStream stream, boolean append) throws IOException
	{
		MacFile.write(path, offset, stream, append);
	}
	
	@Override
	public void print(int c)
	{
		long count;

		do
		{
			count = Darwin.call(Darwin.WRITE, 1, MAGIC.addr(c), 1);
		} while(count < 0 && Darwin.errno() == 4);
	}
}

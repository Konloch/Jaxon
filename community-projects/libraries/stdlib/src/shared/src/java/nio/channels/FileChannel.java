package java.nio.channels;

import java.io.*;
import java.nio.file.*;
import java.platform.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class FileChannel implements Closeable
{
	private final FileSystem.Operations files;
	private long handle;

	private FileChannel(Path path, boolean create) throws IOException
	{
		File file = path.toFile();
		if (file.isDirectory())
			throw new IOException("Cannot open directory for writing: " + file.getPath());

		files = Platform.fileSystem().operations();
		handle = files.lock(file, create);
	}

	public static FileChannel open(Path path, StandardOpenOption a, StandardOpenOption b, StandardOpenOption c) throws IOException
	{
		if ((a != StandardOpenOption.WRITE && b != StandardOpenOption.WRITE && c != StandardOpenOption.WRITE) ||
				(a != StandardOpenOption.CREATE_NEW && b != StandardOpenOption.CREATE_NEW && c != StandardOpenOption.CREATE_NEW) ||
				(a != StandardOpenOption.DELETE_ON_CLOSE && b != StandardOpenOption.DELETE_ON_CLOSE && c != StandardOpenOption.DELETE_ON_CLOSE))
			throw new IllegalArgumentException("Unsupported file channel options");

		return new FileChannel(path, true);
	}

	public static FileChannel open(Path path, StandardOpenOption a, StandardOpenOption b) throws IOException
	{
		if (!(a == StandardOpenOption.WRITE && b == StandardOpenOption.DELETE_ON_CLOSE || a == StandardOpenOption.DELETE_ON_CLOSE && b == StandardOpenOption.WRITE))
			throw new IllegalArgumentException("Unsupported file channel options");

		return new FileChannel(path, false);
	}

	public void close()
	{
		if (handle != -1)
		{
			files.unlock(handle);
			handle = -1;
		}
	}
}

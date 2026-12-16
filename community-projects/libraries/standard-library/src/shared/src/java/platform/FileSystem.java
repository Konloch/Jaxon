package java.platform;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface FileSystem
{
	interface PathKeys
	{
		String pathKey(String path);
	}

	char separator();

	boolean isDirectory(String path);

	boolean isFile(String path);

	boolean doesExist(String path);

	boolean delete(String path);

	boolean createDirectory(String path);

	boolean createFile(String path) throws IOException;

	boolean rename(String oldPath, String newPath);

	long getSize(String path);

	String[] listDirectory(String path);

	InputStream read(String path) throws IOException;

	OutputStream openOutputStream(String path, boolean append) throws IOException;

	void write(String path, int offset, InputStream stream, boolean append) throws IOException;
}

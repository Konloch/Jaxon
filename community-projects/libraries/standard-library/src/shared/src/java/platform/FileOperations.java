package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface FileOperations
{
	String realPath(File file) throws IOException;

	boolean isLink(File file) throws IOException;

	boolean canExecute(File file);

	void copy(File source, File destination, boolean replace) throws IOException;

	boolean move(File source, File destination, boolean replace);

	long lock(File file, boolean create) throws IOException;

	void unlock(long handle);
}

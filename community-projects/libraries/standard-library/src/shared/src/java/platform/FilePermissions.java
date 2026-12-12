package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface FilePermissions
{
	boolean create(File file, int mode) throws IOException;

	int mode(File file) throws IOException;

	void setMode(File file, int mode) throws IOException;
}

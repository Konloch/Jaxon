package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface Installation
{
	long lock(String name, int timeout) throws IOException;

	void releaseMutex(long handle);

	void updateSearchPath(String directory, boolean install) throws IOException;

	boolean retire(File file);

	boolean retireAfterExit(File file);
}

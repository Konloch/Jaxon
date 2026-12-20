package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface WindowsServices
{
	long acquireMutex(String name, int timeout) throws IOException;

	void releaseMutex(long handle);

	String searchPath(boolean machine) throws IOException;

	void setSearchPath(boolean machine, String expected, String value) throws IOException;

	boolean matchesDirectory(String entry, String directory);

	void notifyEnvironmentChanged();

	boolean deleteOpenFile(File file);

	String systemDirectory();

	boolean startHidden(String executable, String commandLine, String name, String value);
}

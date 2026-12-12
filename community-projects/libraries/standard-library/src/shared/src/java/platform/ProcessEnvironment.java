package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface ProcessEnvironment
{
	String platform();

	String getenv(String name);

	File executable();

	int processId();

	InputStream standardInput();
}

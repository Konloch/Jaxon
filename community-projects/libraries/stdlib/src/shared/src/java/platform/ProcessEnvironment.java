package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface ProcessEnvironment
{
	File executable();

	int processId();

	// Inherit the working directory, environment and standard streams and wait for exit.
	// Linux callers need a dynamic executable, for example with libc.so.6 in native.
	int run(File executable, String[] arguments) throws IOException;
}

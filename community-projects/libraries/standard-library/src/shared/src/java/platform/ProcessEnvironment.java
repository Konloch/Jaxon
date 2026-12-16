package java.platform;

import java.io.*;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface ProcessEnvironment
{
	String platform();

	// The running executable's architecture (x86, amd64 or arm64).
	String architecture();

	String getenv(String name);

	File executable();

	int processId();

	// Inherit the working directory, environment and standard streams and wait for exit.
	// Linux callers need a dynamic executable, for example with libc.so.6 in native.
	int run(File executable, String[] arguments) throws IOException;

	InputStream standardInput();
}

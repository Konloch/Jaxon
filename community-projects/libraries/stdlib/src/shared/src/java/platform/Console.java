package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface Console
{
	// Stream 1 is standard output and stream 2 is standard error.
	void print(int stream, int value);

	// True for UTF-16 code units, false for UTF-8 bytes.
	boolean utf16();

	InputStream standardInput();
}

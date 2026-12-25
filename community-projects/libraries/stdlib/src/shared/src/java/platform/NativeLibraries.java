package java.platform;

import java.io.IOException;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface NativeLibraries
{
	long load(String name) throws IOException;
	long function(long handle, String name) throws IOException;
	void close(long handle) throws IOException;
	long call(long address, long a, long b, long c, long d, long e, long f);
	long callback();
}

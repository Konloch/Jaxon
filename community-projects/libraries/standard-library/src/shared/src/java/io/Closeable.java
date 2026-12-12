package java.io;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public interface Closeable extends AutoCloseable
{
	void close() throws IOException;
}

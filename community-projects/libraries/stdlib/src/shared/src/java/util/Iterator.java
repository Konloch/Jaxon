package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface Iterator<E>
{
	boolean hasNext();

	E next();

	void remove();
}

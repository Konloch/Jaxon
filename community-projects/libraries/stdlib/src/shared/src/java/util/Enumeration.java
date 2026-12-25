package java.util;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface Enumeration<E>
{
	boolean hasMoreElements();

	E nextElement();
}

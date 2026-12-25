package java.lang;

import java.util.Iterator;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface Iterable<T>
{
	Iterator<T> iterator();
}

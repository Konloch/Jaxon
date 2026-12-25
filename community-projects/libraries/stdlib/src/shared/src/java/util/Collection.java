package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface Collection<E> extends Iterable<E>
{
	int size();

	boolean isEmpty();

	boolean contains(Object value);

	Object[] toArray();

	boolean add(E value);

	boolean remove(Object value);

	boolean containsAll(Collection<?> values);

	boolean addAll(Collection<? extends E> values);

	boolean removeAll(Collection<?> values);

	boolean retainAll(Collection<?> values);

	void clear();
}

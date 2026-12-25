package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public interface List<E> extends Collection<E>
{
	E get(int index);

	E set(int index, E value);

	void add(int index, E value);

	boolean addAll(int index, Collection<? extends E> values);

	E remove(int index);

	int indexOf(Object value);

	int lastIndexOf(Object value);
}

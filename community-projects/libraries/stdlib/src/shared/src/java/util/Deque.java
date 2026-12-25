package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public interface Deque<E> extends Queue<E>
{
	void addFirst(E value);

	void addLast(E value);

	boolean offerFirst(E value);

	boolean offerLast(E value);

	E removeFirst();

	E removeLast();

	E pollFirst();

	E pollLast();

	E getFirst();

	E getLast();

	E peekFirst();

	E peekLast();

	boolean removeFirstOccurrence(Object value);

	boolean removeLastOccurrence(Object value);

	void push(E value);

	E pop();

	Iterator<E> descendingIterator();
}

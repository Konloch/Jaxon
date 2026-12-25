package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public interface Queue<E> extends Collection<E>
{
	boolean offer(E value);

	E remove();

	E poll();

	E element();

	E peek();
}

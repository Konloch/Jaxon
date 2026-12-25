package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public abstract class AbstractQueue<E> extends AbstractCollection<E> implements Queue<E>
{
	public abstract boolean offer(E value);

	public abstract E poll();

	public abstract E peek();

	@Override
	public boolean add(E value)
	{
		if (!offer(value))
			throw new IllegalStateException("Queue full");

		return true;
	}

	@Override
	public boolean addAll(Collection<? extends E> values)
	{
		if (values == this)
			throw new IllegalArgumentException("Cannot add queue to itself");

		return super.addAll(values);
	}

	public E remove()
	{
		E value = poll();

		if (value == null)
			throw new NoSuchElementException("Queue empty");

		return value;
	}

	public E element()
	{
		E value = peek();

		if (value == null)
			throw new NoSuchElementException("Queue empty");

		return value;
	}

	@Override
	public void clear()
	{
		while (poll() != null)
		{
		}
	}
}

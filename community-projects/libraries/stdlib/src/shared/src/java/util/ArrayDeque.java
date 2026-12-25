package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class ArrayDeque<E> extends AbstractCollection<E> implements Deque<E>, Cloneable
{
	private static final int MAX_CAPACITY = 0x7FFFFFFF / MAGIC.ptrSize - 8;
	private Object[] elements;
	private int head, size, changes;

	public ArrayDeque()
	{
		this(16);
	}

	public ArrayDeque(int initialCapacity)
	{
		if (initialCapacity > MAX_CAPACITY)
			throw new OutOfMemoryError("Deque capacity too large");

		elements = new Object[Math.max(1, initialCapacity)];
	}

	public ArrayDeque(Collection<? extends E> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		elements = values.toArray();
		size = elements.length;
		for (int i = 0; i < size; i++)
			if (elements[i] == null)
				throw new NullPointerException("Null deque element");
	}

	@Override
	public int size()
	{
		return size;
	}

	private int position(int index)
	{
		int offset = head + index;
		return offset >= elements.length ? offset - elements.length : offset;
	}

	private void copyTo(Object[] copy)
	{
		int first = Math.min(size, elements.length - head);
		java.lang.Arrays.copy(elements, head, copy, 0, first);

		if (first < size)
			java.lang.Arrays.copy(elements, 0, copy, first, size - first);
	}

	@Override
	public Object[] toArray()
	{
		Object[] copy = new Object[size];
		copyTo(copy);
		return copy;
	}

	public ArrayDeque<E> clone()
	{
		ArrayDeque<E> copy = new ArrayDeque<E>(size);
		copyTo(copy.elements);
		copy.size = size;
		return copy;
	}

	private void grow()
	{
		if (size >= MAX_CAPACITY)
			throw new OutOfMemoryError("Deque capacity too large");

		Object[] copy = new Object[Math.min(MAX_CAPACITY, size * 2 + 1)];
		copyTo(copy);
		elements = copy;
		head = 0;
	}

	@Override
	public void addFirst(E value)
	{
		if (value == null)
			throw new NullPointerException("Null deque element");

		if (size == elements.length)
			grow();

		head = head == 0 ? elements.length - 1 : head - 1;
		elements[head] = value;
		size++;
		changes++;
	}

	@Override
	public void addLast(E value)
	{
		if (value == null)
			throw new NullPointerException("Null deque element");

		if (size == elements.length)
			grow();

		elements[position(size)] = value;
		size++;
		changes++;
	}

	@Override
	public boolean offerFirst(E value)
	{
		addFirst(value);
		return true;
	}

	@Override
	public boolean offerLast(E value)
	{
		addLast(value);
		return true;
	}

	@Override
	public boolean offer(E value)
	{
		return offerLast(value);
	}

	@Override
	public boolean add(E value)
	{
		return offerLast(value);
	}

	@Override
	public void push(E value)
	{
		addFirst(value);
	}

	@SuppressWarnings("unchecked")
	private E get(int index)
	{
		return (E) elements[position(index)];
	}

	@Override
	public E peekFirst()
	{
		return size == 0 ? null : get(0);
	}

	@Override
	public E peekLast()
	{
		return size == 0 ? null : get(size - 1);
	}

	@Override
	public E peek()
	{
		return peekFirst();
	}

	@Override
	public E pollFirst()
	{
		if (size == 0)
			return null;

		E value = get(0);
		elements[head] = null;
		head = position(1);
		size--;
		changes++;
		return value;
	}

	@Override
	public E pollLast()
	{
		if (size == 0)
			return null;

		E value = get(--size);
		elements[position(size)] = null;
		changes++;
		return value;
	}

	@Override
	public E poll()
	{
		return pollFirst();
	}

	private E requireElement(E value)
	{
		if (value == null)
			throw new NoSuchElementException("Empty deque");

		return value;
	}

	@Override
	public E getFirst()
	{
		return requireElement(peekFirst());
	}

	@Override
	public E getLast()
	{
		return requireElement(peekLast());
	}

	@Override
	public E element()
	{
		return getFirst();
	}

	@Override
	public E removeFirst()
	{
		return requireElement(pollFirst());
	}

	@Override
	public E removeLast()
	{
		return requireElement(pollLast());
	}

	@Override
	public E remove()
	{
		return removeFirst();
	}

	@Override
	public E pop()
	{
		return removeFirst();
	}

	private void delete(int index)
	{
		// Close the gap by shifting the shorter side of the ring.
		if (index < size / 2)
		{
			for (int i = index; i > 0; i--)
				elements[position(i)] = elements[position(i - 1)];

			elements[head] = null;
			head = position(1);
		}
		else
		{
			for (int i = index; i < size - 1; i++)
				elements[position(i)] = elements[position(i + 1)];

			elements[position(size - 1)] = null;
		}

		size--;
		changes++;
	}

	private int find(Object value, boolean reverse)
	{
		if (value == null)
			return -1;

		for (int i = 0; i < size; i++)
		{
			int index = reverse ? size - 1 - i : i;
			if (value.equals(elements[position(index)]))
				return index;
		}

		return -1;
	}

	@Override
	public boolean contains(Object value)
	{
		return find(value, false) >= 0;
	}

	@Override
	public boolean removeFirstOccurrence(Object value)
	{
		int index = find(value, false);
		if (index < 0)
			return false;

		delete(index);
		return true;
	}

	@Override
	public boolean removeLastOccurrence(Object value)
	{
		int index = find(value, true);
		if (index < 0)
			return false;

		delete(index);
		return true;
	}

	@Override
	public boolean remove(Object value)
	{
		return removeFirstOccurrence(value);
	}

	@Override
	public void clear()
	{
		for (int i = 0; i < size; i++)
			elements[position(i)] = null;

		head = 0;
		size = 0;
		changes++;
	}

	@Override
	public Iterator<E> iterator()
	{
		return new Cursor<E>(this, false);
	}

	@Override
	public Iterator<E> descendingIterator()
	{
		return new Cursor<E>(this, true);
	}

	private static class Cursor<E> implements Iterator<E>
	{
		private final ArrayDeque<E> deque;
		private final boolean reverse;
		private int index, expected;
		private boolean removable;

		Cursor(ArrayDeque<E> deque, boolean reverse)
		{
			this.deque = deque;
			this.reverse = reverse;
			index = reverse ? deque.size - 1 : 0;
			expected = deque.changes;
		}

		private void checkChanges()
		{
			if (deque.changes != expected)
				throw new ConcurrentModificationException("Deque changed during iteration");
		}

		@Override
		public boolean hasNext()
		{
			return reverse ? index >= 0 : index < deque.size;
		}

		@Override
		public E next()
		{
			checkChanges();

			if (!hasNext())
				throw new NoSuchElementException("End of deque");

			removable = true;
			return deque.get(reverse ? index-- : index++);
		}

		@Override
		public void remove()
		{
			if (!removable)
				throw new IllegalStateException("No current deque element");

			checkChanges();
			deque.delete(reverse ? index + 1 : --index);
			expected = deque.changes;
			removable = false;
		}
	}
}

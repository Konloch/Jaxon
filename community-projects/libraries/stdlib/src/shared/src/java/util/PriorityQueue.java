package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class PriorityQueue<E> extends AbstractQueue<E>
{
	private static final int MAX_CAPACITY = 0x7FFFFFFF / MAGIC.ptrSize - 8;
	private final Comparator<? super E> comparator;
	private Object[] elements;
	private int size, changes;

	public PriorityQueue()
	{
		this(11, null);
	}

	public PriorityQueue(int initialCapacity)
	{
		this(initialCapacity, null);
	}

	public PriorityQueue(Comparator<? super E> comparator)
	{
		this(11, comparator);
	}

	public PriorityQueue(int initialCapacity, Comparator<? super E> comparator)
	{
		if (initialCapacity < 1)
			throw new IllegalArgumentException("Invalid PriorityQueue capacity");

		if (initialCapacity > MAX_CAPACITY)
			throw new OutOfMemoryError("Queue capacity too large");

		elements = new Object[initialCapacity];
		this.comparator = comparator;
	}

	@SuppressWarnings("unchecked")
	public PriorityQueue(Collection<? extends E> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		if (values instanceof PriorityQueue<?>)
			comparator = (Comparator<? super E>) ((PriorityQueue<?>) values).comparator();
		else if (values instanceof TreeSet<?>)
			comparator = (Comparator<? super E>) ((TreeSet<?>) values).comparator();
		else
			comparator = null;

		elements = values.toArray();
		size = elements.length;

		for (int i = 0; i < size; i++)
			if (elements[i] == null)
				throw new NullPointerException("Missing queue element");

		for (int i = size / 2 - 1; i >= 0; i--)
			siftDown(i, elements[i]);
	}

	public Comparator<? super E> comparator()
	{
		return comparator;
	}

	@Override
	public int size()
	{
		return size;
	}

	@SuppressWarnings("unchecked")
	private int compare(Object first, Object second)
	{
		if (comparator != null)
			return comparator.compare((E) first, (E) second);

		return ((Comparable) first).compareTo(second);
	}

	private int siftUp(int index, Object value)
	{
		while (index > 0)
		{
			int parent = (index - 1) >>> 1;
			if (compare(value, elements[parent]) >= 0)
				break;

			elements[index] = elements[parent];
			index = parent;
		}

		elements[index] = value;
		return index;
	}

	private int siftDown(int index, Object value)
	{
		while (index < size / 2)
		{
			int child = index * 2 + 1;
			if (child + 1 < size && compare(elements[child], elements[child + 1]) > 0)
				child++;

			if (compare(value, elements[child]) <= 0)
				break;

			elements[index] = elements[child];
			index = child;
		}

		elements[index] = value;
		return index;
	}

	@Override
	public boolean offer(E value)
	{
		if (value == null)
			throw new NullPointerException("Missing queue element");

		if (comparator == null && !(value instanceof Comparable<?>))
			throw new ClassCastException("Queue element is not comparable");

		if (size == elements.length)
		{
			if (size >= MAX_CAPACITY)
				throw new OutOfMemoryError("Queue capacity too large");

			int capacity = Math.min(MAX_CAPACITY, size + size / 2 + 1);
			Object[] copy = new Object[capacity];
			java.lang.Arrays.copy(elements, 0, copy, 0, size);
			elements = copy;
		}

		siftUp(size, value);
		size++;
		changes++;
		return true;
	}

	@Override
	@SuppressWarnings("unchecked")
	public E peek()
	{
		return size == 0 ? null : (E) elements[0];
	}

	@Override
	public E poll()
	{
		E value = peek();
		if (value != null)
			removeAt(0);

		return value;
	}

	private int indexOf(Object value)
	{
		if (value != null)
			for (int i = 0; i < size; i++)
				if (value.equals(elements[i]))
					return i;

		return -1;
	}

	@Override
	public boolean contains(Object value)
	{
		return indexOf(value) >= 0;
	}

	@Override
	public boolean remove(Object value)
	{
		int index = indexOf(value);
		if (index < 0)
			return false;

		removeAt(index);
		return true;
	}

	// Return the replacement only if it moved behind the iterator.
	@SuppressWarnings("unchecked")
	private E removeAt(int index)
	{
		changes++;
		E last = (E) elements[--size];
		elements[size] = null;

		if (index == size || siftDown(index, last) != index)
			return null;

		if (index > 0 && siftUp(index, last) < index)
			return last;

		return null;
	}

	@Override
	public void clear()
	{
		for (int i = 0; i < size; i++)
			elements[i] = null;

		size = 0;
		changes++;
	}

	@Override
	public Object[] toArray()
	{
		return java.lang.Arrays.clone(elements, 0, 0, size);
	}

	@Override
	public Iterator<E> iterator()
	{
		return new Cursor<E>(this);
	}

	private static class Cursor<E> implements Iterator<E>
	{
		private final PriorityQueue<E> queue;
		private ArrayList<E> moved;
		private int index, expected, nextMoved;
		private E current;

		Cursor(PriorityQueue<E> queue)
		{
			this.queue = queue;
			expected = queue.changes;
		}

		private void checkChanges()
		{
			if (queue.changes != expected)
				throw new ConcurrentModificationException("Queue changed during iteration");
		}

		@Override
		public boolean hasNext()
		{
			return index < queue.size || moved != null && nextMoved < moved.size();
		}

		@Override
		@SuppressWarnings("unchecked")
		public E next()
		{
			checkChanges();

			if (!hasNext())
				throw new NoSuchElementException("End of queue");

			if (index < queue.size)
				current = (E) queue.elements[index++];
			else
				current = moved.get(nextMoved++);

			return current;
		}

		@Override
		public void remove()
		{
			checkChanges();

			if (current == null)
				throw new IllegalStateException("No current queue element");

			if (nextMoved == 0)
			{
				E value = queue.removeAt(index - 1);

				if (value == null)
					index--;
				else
				{
					if (moved == null)
						moved = new ArrayList<E>();

					moved.add(value);
				}
			}
			else
			{
				for (int i = 0; i < queue.size; i++)
					if (queue.elements[i] == current)
					{
						queue.removeAt(i);
						break;
					}
			}

			current = null;
			expected = queue.changes;
		}
	}
}

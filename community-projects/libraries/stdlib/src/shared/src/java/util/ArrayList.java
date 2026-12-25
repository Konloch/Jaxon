package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class ArrayList<E> extends AbstractCollection<E> implements List<E>
{
	// Leave space for the array header when the runtime converts references to bytes.
	private static final int MAX_CAPACITY = 0x7FFFFFFF / MAGIC.ptrSize - 8;
	private Object[] elements;
	private int size, changes;

	public ArrayList()
	{
		this(10);
	}

	public ArrayList(int initialCapacity)
	{
		if (initialCapacity < 0)
			throw new IllegalArgumentException("Negative ArrayList capacity");

		elements = allocate(initialCapacity);
	}

	public ArrayList(Collection<? extends E> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		elements = values.toArray();
		size = elements.length;
	}

	private static Object[] allocate(int capacity)
	{
		if (capacity > MAX_CAPACITY)
			throw new OutOfMemoryError("List capacity too large");

		return new Object[capacity];
	}

	private void resize(int capacity)
	{
		Object[] copy = allocate(capacity);
		java.lang.Arrays.copy(elements, 0, copy, 0, size);
		elements = copy;
		changes++;
	}

	private int growthCapacity(int minCapacity)
	{
		int capacity = Math.min(MAX_CAPACITY, elements.length + elements.length / 2);
		return Math.max(minCapacity, capacity);
	}

	public void ensureCapacity(int minCapacity)
	{
		if (minCapacity > elements.length)
			resize(growthCapacity(minCapacity));
	}

	public void trimToSize()
	{
		if (size < elements.length)
			resize(size);
		else
			changes++;
	}

	@Override
	public int size()
	{
		return size;
	}

	@Override
	public Object[] toArray()
	{
		return java.lang.Arrays.clone(elements, 0, 0, size);
	}

	private void checkIndex(int index, int limit)
	{
		if (index < 0 || index >= limit)
			throw new IndexOutOfBoundsException("Index " + index + ", size " + size);
	}

	@Override
	@SuppressWarnings("unchecked")
	public E get(int index)
	{
		checkIndex(index, size);
		return (E) elements[index];
	}

	@Override
	public E set(int index, E value)
	{
		E previous = get(index);
		elements[index] = value;
		return previous;
	}

	void sortValues(Comparator<?> comparator)
	{
		int expected = changes;
		Arrays.sortValues(elements, 0, size, comparator);

		if (changes != expected)
			throw new ConcurrentModificationException("List changed during sort");

		changes++;
	}

	private void insert(int index, int count)
	{
		int length = size + count;
		if (length < 0)
			throw new OutOfMemoryError("List capacity too large");

		if (length > elements.length)
		{
			// Copy the tail directly to its final position when growing.
			Object[] copy = allocate(growthCapacity(length));

			if (index > 0)
				java.lang.Arrays.copy(elements, 0, copy, 0, index);

			if (index < size)
				java.lang.Arrays.copy(elements, index, copy, index + count, size - index);

			elements = copy;
		}
		else if (index < size)
			java.lang.Arrays.copy(elements, index, elements, index + count, size - index);

		size = length;
		changes++;
	}

	@Override
	public boolean add(E value)
	{
		add(size, value);
		return true;
	}

	@Override
	public void add(int index, E value)
	{
		checkIndex(index, size + 1);
		insert(index, 1);
		elements[index] = value;
	}

	@Override
	public boolean addAll(Collection<? extends E> values)
	{
		return addAll(size, values);
	}

	@Override
	public boolean addAll(int index, Collection<? extends E> values)
	{
		checkIndex(index, size + 1);

		if (values == null)
			throw new NullPointerException("Missing collection");

		// Snapshot before moving elements so the source can be this list.
		Object[] copy = values.toArray();

		if (copy.length == 0)
		{
			changes++;
			return false;
		}

		insert(index, copy.length);
		java.lang.Arrays.copy(copy, 0, elements, index, copy.length);
		return true;
	}

	@Override
	public E remove(int index)
	{
		E previous = get(index);

		if (index < size - 1)
			java.lang.Arrays.copy(elements, index + 1, elements, index, size - index - 1);

		elements[--size] = null;
		changes++;
		return previous;
	}

	@Override
	public boolean remove(Object value)
	{
		int index = indexOf(value);
		if (index < 0)
			return false;

		remove(index);
		return true;
	}

	private static boolean equal(Object value, Object other)
	{
		return value == other || value != null && value.equals(other);
	}

	@Override
	public boolean contains(Object value)
	{
		return indexOf(value) >= 0;
	}

	@Override
	public int indexOf(Object value)
	{
		for (int i = 0; i < size; i++)
			if (equal(value, elements[i]))
				return i;

		return -1;
	}

	@Override
	public int lastIndexOf(Object value)
	{
		for (int i = size - 1; i >= 0; i--)
			if (equal(value, elements[i]))
				return i;

		return -1;
	}

	@Override
	public boolean removeAll(Collection<?> values)
	{
		return compact(values, false);
	}

	@Override
	public boolean retainAll(Collection<?> values)
	{
		return compact(values, true);
	}

	private boolean compact(Collection<?> values, boolean retain)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		int expected = changes;
		int read = 0, write = 0;

		try
		{
			while (read < size)
			{
				Object value = elements[read];
				boolean keep = values.contains(value) == retain;

				if (changes != expected)
					throw new ConcurrentModificationException("List changed during removal");

				if (keep)
				{
					if (write != read)
						elements[write] = value;

					write++;
				}

				read++;
			}
		}
		finally
		{
			// If contains throws, preserve the untested suffix after the retained values.
			if (write < read && changes == expected)
			{
				if (read < size)
					java.lang.Arrays.copy(elements, read, elements, write, size - read);

				int remaining = size - (read - write);
				for (int i = remaining; i < size; i++)
					elements[i] = null;

				size = remaining;
				changes++;
			}
		}

		return write < read;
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
	public Iterator<E> iterator()
	{
		return new Cursor<E>(this);
	}

	private static class Cursor<E> implements Iterator<E>
	{
		private final ArrayList<E> list;
		private int index, expected;
		private boolean removable;

		Cursor(ArrayList<E> list)
		{
			this.list = list;
			expected = list.changes;
		}

		private void checkChanges()
		{
			if (list.changes != expected)
				throw new ConcurrentModificationException("List changed during iteration");
		}

		@Override
		public boolean hasNext()
		{
			return index != list.size;
		}

		@Override
		public E next()
		{
			checkChanges();

			if (!hasNext())
				throw new NoSuchElementException("End of list");

			removable = true;
			return list.get(index++);
		}

		@Override
		public void remove()
		{
			if (!removable)
				throw new IllegalStateException("No current list element");

			checkChanges();
			list.remove(--index);
			expected = list.changes;
			removable = false;
		}
	}

	@Override
	public boolean equals(Object value)
	{
		if (value == this)
			return true;

		if (!(value instanceof List<?>))
			return false;

		List<?> list = (List<?>) value;
		Iterator<?> iterator = list.iterator();
		for (int i = 0; i < size; i++)
			if (!iterator.hasNext() || !equal(elements[i], iterator.next()))
				return false;

		return !iterator.hasNext();
	}

	@Override
	public int hashCode()
	{
		int hash = 1;
		for (int i = 0; i < size; i++)
		{
			Object element = elements[i];
			hash = 31 * hash + (element == null ? 0 : element.hashCode());
		}

		return hash;
	}
}

package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class LinkedList<E> extends AbstractCollection<E> implements List<E>, Deque<E>
{
	private Node<E> first, last;
	private int size, changes;

	public LinkedList()
	{
	}

	public LinkedList(Collection<? extends E> values)
	{
		addAll(values);
	}

	private static class Node<E>
	{
		E value;
		Node<E> previous, next;

		Node(E value, Node<E> previous, Node<E> next)
		{
			this.value = value;
			this.previous = previous;
			this.next = next;
		}
	}

	@Override
	public int size()
	{
		return size;
	}

	private Node<E> nodeAt(int index)
	{
		if (index < 0 || index >= size)
			throw new IndexOutOfBoundsException("Index " + index + ", size " + size);

		if (index < size / 2)
		{
			Node<E> node = first;
			for (int i = 0; i < index; i++)
				node = node.next;

			return node;
		}

		Node<E> node = last;
		for (int i = size - 1; i > index; i--)
			node = node.previous;

		return node;
	}

	private void insertBefore(Node<E> next, E value)
	{
		if (size == 0x7FFFFFFF)
			throw new OutOfMemoryError("List capacity too large");

		Node<E> previous = next == null ? last : next.previous;
		Node<E> node = new Node<E>(value, previous, next);

		if (previous == null)
			first = node;
		else
			previous.next = node;

		if (next == null)
			last = node;
		else
			next.previous = node;

		size++;
		changes++;
	}

	private E unlink(Node<E> node)
	{
		if (node == null)
			throw new NoSuchElementException("Empty list");

		if (node.previous == null)
			first = node.next;
		else
			node.previous.next = node.next;

		if (node.next == null)
			last = node.previous;
		else
			node.next.previous = node.previous;

		E value = node.value;
		node.value = null;
		node.previous = null;
		node.next = null;
		size--;
		changes++;
		return value;
	}

	@Override
	public E get(int index)
	{
		return nodeAt(index).value;
	}

	@Override
	public E set(int index, E value)
	{
		Node<E> node = nodeAt(index);
		E previous = node.value;
		node.value = value;
		return previous;
	}

	@Override
	public boolean add(E value)
	{
		addLast(value);
		return true;
	}

	@Override
	public void add(int index, E value)
	{
		insertBefore(index == size ? null : nodeAt(index), value);
	}

	@Override
	public boolean addAll(Collection<? extends E> values)
	{
		return addAll(size, values);
	}

	@Override
	@SuppressWarnings("unchecked")
	public boolean addAll(int index, Collection<? extends E> values)
	{
		Node<E> next = index == size ? null : nodeAt(index);

		if (values == null)
			throw new NullPointerException("Missing collection");

		// Snapshot before insertion so the source can be this list.
		Object[] copy = values.toArray();
		for (int i = 0; i < copy.length; i++)
			insertBefore(next, (E) copy[i]);

		return copy.length != 0;
	}

	@Override
	public E remove(int index)
	{
		return unlink(nodeAt(index));
	}

	private static boolean equal(Object value, Object other)
	{
		return value == other || value != null && value.equals(other);
	}

	@Override
	public int indexOf(Object value)
	{
		int index = 0;
		for (Node<E> node = first; node != null; node = node.next)
		{
			if (equal(value, node.value))
				return index;

			index++;
		}

		return -1;
	}

	@Override
	public int lastIndexOf(Object value)
	{
		int index = size - 1;
		for (Node<E> node = last; node != null; node = node.previous)
		{
			if (equal(value, node.value))
				return index;

			index--;
		}

		return -1;
	}

	@Override
	public void clear()
	{
		Node<E> node = first;
		while (node != null)
		{
			Node<E> next = node.next;
			node.previous = null;
			node.next = null;
			node.value = null;
			node = next;
		}

		first = null;
		last = null;
		size = 0;
		changes++;
	}

	@Override
	public void addFirst(E value)
	{
		insertBefore(first, value);
	}

	@Override
	public void addLast(E value)
	{
		insertBefore(null, value);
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
	public E removeFirst()
	{
		return unlink(first);
	}

	@Override
	public E removeLast()
	{
		return unlink(last);
	}

	@Override
	public E remove()
	{
		return removeFirst();
	}

	@Override
	public E pollFirst()
	{
		return first == null ? null : unlink(first);
	}

	@Override
	public E pollLast()
	{
		return last == null ? null : unlink(last);
	}

	@Override
	public E poll()
	{
		return pollFirst();
	}

	@Override
	public E getFirst()
	{
		if (first == null)
			throw new NoSuchElementException("Empty list");

		return first.value;
	}

	@Override
	public E getLast()
	{
		if (last == null)
			throw new NoSuchElementException("Empty list");

		return last.value;
	}

	@Override
	public E element()
	{
		return getFirst();
	}

	@Override
	public E peekFirst()
	{
		return first == null ? null : first.value;
	}

	@Override
	public E peekLast()
	{
		return last == null ? null : last.value;
	}

	@Override
	public E peek()
	{
		return peekFirst();
	}

	@Override
	public void push(E value)
	{
		addFirst(value);
	}

	@Override
	public E pop()
	{
		return removeFirst();
	}

	@Override
	public boolean remove(Object value)
	{
		for (Node<E> node = first; node != null; node = node.next)
		{
			if (equal(value, node.value))
			{
				unlink(node);
				return true;
			}
		}

		return false;
	}

	@Override
	public boolean removeFirstOccurrence(Object value)
	{
		return remove(value);
	}

	@Override
	public boolean removeLastOccurrence(Object value)
	{
		for (Node<E> node = last; node != null; node = node.previous)
		{
			if (equal(value, node.value))
			{
				unlink(node);
				return true;
			}
		}

		return false;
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
		private final LinkedList<E> list;
		private final boolean reverse;
		private Node<E> next, current;
		private int expected;

		Cursor(LinkedList<E> list, boolean reverse)
		{
			this.list = list;
			this.reverse = reverse;
			next = reverse ? list.last : list.first;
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
			return next != null;
		}

		@Override
		public E next()
		{
			checkChanges();

			if (next == null)
				throw new NoSuchElementException("End of list");

			current = next;
			next = reverse ? current.previous : current.next;
			return current.value;
		}

		@Override
		public void remove()
		{
			checkChanges();

			if (current == null)
				throw new IllegalStateException("No current list element");

			list.unlink(current);
			expected = list.changes;
			current = null;
		}
	}

	@Override
	public boolean equals(Object value)
	{
		if (value == this)
			return true;

		if (!(value instanceof List<?>))
			return false;

		Iterator<?> iterator = ((List<?>) value).iterator();
		for (Node<E> node = first; node != null; node = node.next)
			if (!iterator.hasNext() || !equal(node.value, iterator.next()))
				return false;

		return !iterator.hasNext();
	}

	@Override
	public int hashCode()
	{
		int hash = 1;
		for (Node<E> node = first; node != null; node = node.next)
			hash = 31 * hash + (node.value == null ? 0 : node.value.hashCode());

		return hash;
	}
}

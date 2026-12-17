package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public abstract class AbstractCollection<E> implements Collection<E>
{
	public abstract Iterator<E> iterator();

	public abstract int size();

	public boolean isEmpty()
	{
		return size() == 0;
	}

	public boolean contains(Object value)
	{
		Iterator<E> iterator = iterator();
		while (iterator.hasNext())
		{
			E entry = iterator.next();
			if (value == null ? entry == null : value.equals(entry))
				return true;
		}

		return false;
	}

	public Object[] toArray()
	{
		// The collection can change between the size estimate and iteration.
		Object[] values = new Object[size()];
		int count = 0;
		Iterator<E> iterator = iterator();
		while (iterator.hasNext())
		{
			if (count == values.length)
			{
				int limit = 0x7FFFFFFF / MAGIC.ptrSize - 8;

				if (count >= limit)
					throw new OutOfMemoryError("Collection too large");

				Object[] copy = new Object[Math.min(limit, count + count / 2 + 1)];
				java.lang.Arrays.copy(values, 0, copy, 0, count);
				values = copy;
			}

			values[count++] = iterator.next();
		}

		return count == values.length ? values : java.lang.Arrays.clone(values, 0, 0, count);
	}

	public boolean add(E value)
	{
		throw new UnsupportedOperationException("Cannot add to this collection");
	}

	public boolean remove(Object value)
	{
		Iterator<E> iterator = iterator();
		while (iterator.hasNext())
		{
			E entry = iterator.next();
			if (value == null ? entry == null : value.equals(entry))
			{
				iterator.remove();
				return true;
			}
		}

		return false;
	}

	public boolean containsAll(Collection<?> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		Iterator<?> iterator = values.iterator();
		while (iterator.hasNext())
			if (!contains(iterator.next()))
				return false;

		return true;
	}

	public boolean addAll(Collection<? extends E> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		boolean changed = false;
		Iterator<? extends E> iterator = values.iterator();
		while (iterator.hasNext())
			if (add(iterator.next()))
				changed = true;

		return changed;
	}

	public boolean removeAll(Collection<?> values)
	{
		return filter(values, false);
	}

	public boolean retainAll(Collection<?> values)
	{
		return filter(values, true);
	}

	private boolean filter(Collection<?> values, boolean retain)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");

		boolean changed = false;
		Iterator<E> iterator = iterator();
		while (iterator.hasNext())
		{
			if (values.contains(iterator.next()) != retain)
			{
				iterator.remove();
				changed = true;
			}
		}

		return changed;
	}

	public void clear()
	{
		Iterator<E> iterator = iterator();
		while (iterator.hasNext())
		{
			iterator.next();
			iterator.remove();
		}
	}

	public String toString()
	{
		Iterator<E> iterator = iterator();

		if (!iterator.hasNext())
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');

		while (true)
		{
			E value = iterator.next();

			if (value == this)
				result.append("(this Collection)");
			else
				result.append(value);

			if (!iterator.hasNext())
				return result.append(']').toString();

			result.append(", ");
		}
	}
}

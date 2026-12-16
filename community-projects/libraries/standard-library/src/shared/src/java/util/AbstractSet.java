package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public abstract class AbstractSet<E> extends AbstractCollection<E> implements Set<E>
{
	@Override
	public boolean equals(Object value)
	{
		if (value == this)
			return true;

		if (!(value instanceof Set<?>))
			return false;

		Set<?> set = (Set<?>) value;

		if (set.size() != size())
			return false;

		try
		{
			return containsAll(set);
		}
		catch (NullPointerException ignored)
		{
			return false;
		}
		catch (ClassCastException ignored)
		{
			return false;
		}
	}

	@Override
	public int hashCode()
	{
		int hash = 0;
		Iterator<E> iterator = iterator();
		while (iterator.hasNext())
		{
			E value = iterator.next();
			if (value != null)
				hash += value.hashCode();
		}

		return hash;
	}
}

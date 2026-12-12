package java.util;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public final class Collections
{
	private Collections()
	{
	}

	private static void checkCollection(Collection<?> values)
	{
		if (values == null)
			throw new NullPointerException("Missing collection");
	}

	public static void reverse(List<?> list)
	{
		checkCollection(list);

		int end = list.size() - 1;
		for (int i = 0; i < end; i++)
			swapValues(list, i, end--);
	}

	public static void swap(List<?> list, int i, int j)
	{
		checkCollection(list);
		swapValues(list, i, j);
	}

	private static <T> void swapValues(List<T> list, int i, int j)
	{
		T value = list.get(i);
		list.set(i, list.set(j, value));
	}

	public static <T> void fill(List<? super T> list, T value)
	{
		checkCollection(list);

		int size = list.size();
		for (int i = 0; i < size; i++)
			list.set(i, value);
	}

	public static <T> void copy(List<? super T> destination, List<? extends T> source)
	{
		checkCollection(destination);
		checkCollection(source);

		int size = source.size();
		if (size > destination.size())
			throw new IndexOutOfBoundsException("Source does not fit in destination");

		for (int i = 0; i < size; i++)
			destination.set(i, source.get(i));
	}

	public static <T> boolean replaceAll(List<T> list, T oldValue, T newValue)
	{
		checkCollection(list);

		boolean changed = false;
		int size = list.size();
		for (int i = 0; i < size; i++)
		{
			T value = list.get(i);
			if (oldValue == null ? value == null : oldValue.equals(value))
			{
				list.set(i, newValue);
				changed = true;
			}
		}

		return changed;
	}

	public static int frequency(Collection<?> values, Object value)
	{
		checkCollection(values);

		int count = 0;
		Iterator<?> iterator = values.iterator();
		while (iterator.hasNext())
		{
			Object entry = iterator.next();
			if (value == null ? entry == null : value.equals(entry))
				count++;
		}

		return count;
	}

	public static boolean disjoint(Collection<?> first, Collection<?> second)
	{
		checkCollection(first);
		checkCollection(second);

		Iterator<?> iterator = first.iterator();
		while (iterator.hasNext())
			if (second.contains(iterator.next()))
				return false;

		return true;
	}
}

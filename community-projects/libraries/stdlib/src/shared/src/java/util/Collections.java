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

	public static <T extends Comparable<? super T>> void sort(List<T> list)
	{
		sort(list, null);
	}

	@SuppressWarnings("unchecked")
	public static <T> void sort(List<T> list, Comparator<? super T> comparator)
	{
		checkCollection(list);

		if (list instanceof ArrayList<?>)
		{
			((ArrayList<?>) list).sortValues(comparator);
			return;
		}

		Object[] values = list.toArray();
		Arrays.sortValues(values, 0, values.length, comparator);

		for (int i = 0; i < values.length; i++)
			list.set(i, (T) values[i]);
	}

	public static <T> int binarySearch(List<? extends Comparable<? super T>> list, T key)
	{
		return search(list, key, null);
	}

	public static <T> int binarySearch(List<? extends T> list, T key, Comparator<? super T> comparator)
	{
		return search(list, key, comparator);
	}

	private static int search(List<?> list, Object key, Comparator<?> comparator)
	{
		checkCollection(list);

		int low = 0, high = list.size() - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			int result = Arrays.compare(list.get(middle), key, comparator);

			if (result < 0)
				low = middle + 1;
			else if (result > 0)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static <T extends Comparable<? super T>> T min(Collection<? extends T> values)
	{
		return extreme(values, null, true);
	}

	public static <T> T min(Collection<? extends T> values, Comparator<? super T> comparator)
	{
		return extreme(values, comparator, true);
	}

	public static <T extends Comparable<? super T>> T max(Collection<? extends T> values)
	{
		return extreme(values, null, false);
	}

	public static <T> T max(Collection<? extends T> values, Comparator<? super T> comparator)
	{
		return extreme(values, comparator, false);
	}

	private static <T> T extreme(Collection<? extends T> values, Comparator<? super T> comparator, boolean minimum)
	{
		checkCollection(values);

		Iterator<? extends T> iterator = values.iterator();
		T best = iterator.next();
		while (iterator.hasNext())
		{
			T value = iterator.next();
			int result = Arrays.compare(value, best, comparator);

			if (minimum ? result < 0 : result > 0)
				best = value;
		}

		return best;
	}

	public static void rotate(List<?> list, int distance)
	{
		checkCollection(list);

		int size = list.size();
		if (size < 2)
			return;

		distance %= size;
		if (distance < 0)
			distance += size;

		if (distance != 0)
			rotateValues(list, size, distance);
	}

	private static <T> void rotateValues(List<T> list, int size, int distance)
	{
		int wrap = size - distance;
		int moved = 0;
		for (int start = 0; moved < size; start++)
		{
			int index = start;
			T value = list.get(start);
			do
			{
				index = index >= wrap ? index - wrap : index + distance;
				value = list.set(index, value);
				moved++;
			}
			while (index != start);
		}
	}

	public static void shuffle(List<?> list)
	{
		shuffle(list, new Random());
	}

	public static void shuffle(List<?> list, Random random)
	{
		checkCollection(list);

		int size = list.size();
		if (size > 1 && random == null)
			throw new NullPointerException("Missing random generator");

		for (int i = size; i > 1; i--)
			swapValues(list, i - 1, random.nextInt(i));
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

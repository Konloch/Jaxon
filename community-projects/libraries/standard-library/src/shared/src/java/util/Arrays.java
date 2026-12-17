package java.util;

import rte.DynamicRuntime;
import rte.SArray;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Arrays
{
	@SuppressWarnings("unchecked")
	public static <T> T[] copyOf(T[] source, int length)
	{
		checkCopy(source, length);

		SArray array = (SArray) (Object) source;
		T[] copy = (T[]) (Object) DynamicRuntime.newArray(length, array._r_dim, -1, array._r_stdType, array._r_unitType);
		java.lang.Arrays.copy(source, 0, copy, 0, Math.min(source.length, length));

		return copy;
	}

	public static int[] copyOf(int[] source, int length)
	{
		checkCopy(source, length);

		int[] copy = new int[length];
		java.lang.Arrays.copy(source, 0, copy, 0, Math.min(source.length, length));

		return copy;
	}

	public static byte[] copyOf(byte[] source, int length)
	{
		checkCopy(source, length);

		byte[] copy = new byte[length];
		java.lang.Arrays.copy(source, 0, copy, 0, Math.min(source.length, length));

		return copy;
	}

	private static void checkCopy(Object source, int length)
	{
		if (source == null)
			throw new NullPointerException("Missing array");

		if (length < 0)
			throw new NegativeArraySizeException(String.valueOf(length));
	}

	public static void sort(int[] values)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int gap = values.length / 2; gap > 0; gap /= 2)
			for (int i = gap; i < values.length; i++)
			{
				int value = values[i], j = i;
				while (j >= gap && values[j - gap] > value)
				{
					values[j] = values[j - gap];
					j -= gap;
				}

				values[j] = value;
			}
	}

	public static void sort(Object[] values)
	{
		sort(values, null);
	}

	public static void sort(Object[] values, int fromIndex, int toIndex)
	{
		sort(values, fromIndex, toIndex, null);
	}

	public static <T> void sort(T[] values, Comparator<? super T> comparator)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		sortValues(values, 0, values.length, comparator);
	}

	public static <T> void sort(T[] values, int fromIndex, int toIndex, Comparator<? super T> comparator)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		if (fromIndex > toIndex)
			throw new IllegalArgumentException("Invalid sort range");

		if (fromIndex < 0 || toIndex > values.length)
			throw new ArrayIndexOutOfBoundsException(fromIndex < 0 ? fromIndex : toIndex);

		sortValues(values, fromIndex, toIndex, comparator);
	}

	static void sortValues(Object[] values, int start, int end, Comparator<?> comparator)
	{
		int length = end - start;
		if (length > 1)
			mergeSort(values, start, end, new Object[length / 2], comparator);
	}

	private static void mergeSort(Object[] values, int start, int end, Object[] copy, Comparator<?> comparator)
	{
		if (end - start < 2)
			return;

		int middle = start + (end - start) / 2;
		mergeSort(values, start, middle, copy, comparator);
		mergeSort(values, middle, end, copy, comparator);

		if (compare(values[middle - 1], values[middle], comparator) <= 0)
			return;

		int length = middle - start;
		java.lang.Arrays.copy(values, start, copy, 0, length);

		int left = 0, right = middle;
		for (int i = start; left < length; i++)
		{
			if (right == end || compare(copy[left], values[right], comparator) <= 0)
				values[i] = copy[left++];
			else
				values[i] = values[right++];
		}
	}

	@SuppressWarnings("unchecked")
	private static int compare(Object first, Object second, Comparator comparator)
	{
		if (comparator != null)
			return comparator.compare(first, second);

		if (first == null || second == null)
			throw new NullPointerException("Missing value");

		return ((Comparable) first).compareTo(second);
	}
}

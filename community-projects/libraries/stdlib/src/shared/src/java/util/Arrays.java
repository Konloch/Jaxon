package java.util;

import rte.DynamicRuntime;
import rte.SArray;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Arrays
{
	private static final int INSERTION_SORT_THRESHOLD = 16;

	private static void checkRange(int length, int fromIndex, int toIndex)
	{
		if (fromIndex > toIndex)
			throw new IllegalArgumentException("Invalid array range");

		if (fromIndex < 0 || toIndex > length)
			throw new ArrayIndexOutOfBoundsException(fromIndex < 0 ? fromIndex : toIndex);
	}

	public static int binarySearch(byte[] values, byte key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(byte[] values, int fromIndex, int toIndex, byte key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			byte value = values[middle];

			if (value < key)
				low = middle + 1;
			else if (value > key)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(short[] values, short key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(short[] values, int fromIndex, int toIndex, short key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			short value = values[middle];

			if (value < key)
				low = middle + 1;
			else if (value > key)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(char[] values, char key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(char[] values, int fromIndex, int toIndex, char key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			char value = values[middle];

			if (value < key)
				low = middle + 1;
			else if (value > key)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(int[] values, int key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(int[] values, int fromIndex, int toIndex, int key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			int value = values[middle];

			if (value < key)
				low = middle + 1;
			else if (value > key)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(long[] values, long key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(long[] values, int fromIndex, int toIndex, long key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			long value = values[middle];

			if (value < key)
				low = middle + 1;
			else if (value > key)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(float[] values, float key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(float[] values, int fromIndex, int toIndex, float key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			int order = Float.compare(values[middle], key);

			if (order < 0)
				low = middle + 1;
			else if (order > 0)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(double[] values, double key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key);
	}

	public static int binarySearch(double[] values, int fromIndex, int toIndex, double key)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			int order = Double.compare(values[middle], key);

			if (order < 0)
				low = middle + 1;
			else if (order > 0)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

	public static int binarySearch(Object[] values, Object key)
	{
		return binarySearch(values, key, null);
	}

	public static int binarySearch(Object[] values, int fromIndex, int toIndex, Object key)
	{
		return binarySearch(values, fromIndex, toIndex, key, null);
	}

	public static <T> int binarySearch(T[] values, T key, Comparator<? super T> comparator)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		return binarySearch(values, 0, values.length, key, comparator);
	}

	public static <T> int binarySearch(T[] values, int fromIndex, int toIndex, T key, Comparator<? super T> comparator)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		int low = fromIndex, high = toIndex - 1;
		while (low <= high)
		{
			int middle = (low + high) >>> 1;
			int order = compare(values[middle], key, comparator);

			if (order < 0)
				low = middle + 1;
			else if (order > 0)
				high = middle - 1;
			else
				return middle;
		}

		return -low - 1;
	}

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

	private static int copyRangeLength(Object source, int fromIndex, int toIndex)
	{
		if (source == null)
			throw new NullPointerException("Missing array");

		if (fromIndex > toIndex)
			throw new IllegalArgumentException("Invalid copy range");

		if (fromIndex < 0 || fromIndex > ((SArray) source).length)
			throw new ArrayIndexOutOfBoundsException(fromIndex);

		return toIndex - fromIndex;
	}

	@SuppressWarnings("unchecked")
	public static <T> T[] copyOfRange(T[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		SArray array = (SArray) (Object) source;
		T[] copy = (T[]) (Object) DynamicRuntime.newArray(length, array._r_dim, -1, array._r_stdType, array._r_unitType);
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static boolean[] copyOfRange(boolean[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		boolean[] copy = new boolean[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static byte[] copyOfRange(byte[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		byte[] copy = new byte[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static short[] copyOfRange(short[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		short[] copy = new short[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static char[] copyOfRange(char[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		char[] copy = new char[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static int[] copyOfRange(int[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		int[] copy = new int[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static long[] copyOfRange(long[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		long[] copy = new long[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static float[] copyOfRange(float[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		float[] copy = new float[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static double[] copyOfRange(double[] source, int fromIndex, int toIndex)
	{
		int length = copyRangeLength(source, fromIndex, toIndex);
		double[] copy = new double[length];
		java.lang.Arrays.copy(source, fromIndex, copy, 0, Math.min(source.length - fromIndex, length));

		return copy;
	}

	public static void fill(boolean[] values, boolean value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(boolean[] values, int fromIndex, int toIndex, boolean value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(byte[] values, byte value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(byte[] values, int fromIndex, int toIndex, byte value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(short[] values, short value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(short[] values, int fromIndex, int toIndex, short value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(char[] values, char value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(char[] values, int fromIndex, int toIndex, char value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(int[] values, int value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(int[] values, int fromIndex, int toIndex, int value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(long[] values, long value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(long[] values, int fromIndex, int toIndex, long value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(float[] values, float value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(float[] values, int fromIndex, int toIndex, float value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(double[] values, double value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(double[] values, int fromIndex, int toIndex, double value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void fill(Object[] values, Object value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		for (int i = 0; i < values.length; i++)
			values[i] = value;
	}

	public static void fill(Object[] values, int fromIndex, int toIndex, Object value)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		checkRange(values.length, fromIndex, toIndex);

		for (int i = fromIndex; i < toIndex; i++)
			values[i] = value;
	}

	public static void sort(int[] values)
	{
		if (values == null)
			throw new NullPointerException("Missing array");

		int length = values.length;

		if (length < 2)
			return;

		int depth = length <= INSERTION_SORT_THRESHOLD ? 0 : 2 * (31 - Integer.numberOfLeadingZeros(length));
		introSort(values, 0, length, depth);
	}

	private static void introSort(int[] values, int start, int end, int depth)
	{
		while (end - start > INSERTION_SORT_THRESHOLD)
		{
			int i = start + 1;
			while (i < end && values[i - 1] <= values[i])
				i++;

			if (i == end)
				return;

			if (depth == 0)
			{
				heapSort(values, start, end);
				return;
			}

			depth--;

			int first = values[start], last = values[end - 1], pivot = values[(start + end) >>> 1];

			if (first > last)
			{
				values[start] = last;
				values[end - 1] = first;
			}

			if (pivot < values[start])
				pivot = values[start];
			else if (pivot > values[end - 1])
				pivot = values[end - 1];

			int left = start, right = end - 1;
			while (left <= right)
			{
				while (values[left] < pivot)
					left++;

				while (values[right] > pivot)
					right--;

				if (left > right)
					break;

				int value = values[left];
				values[left++] = values[right];
				values[right--] = value;
			}

			if (right + 1 - start < end - left)
			{
				introSort(values, start, right + 1, depth);
				start = left;
			}
			else
			{
				introSort(values, left, end, depth);
				end = right + 1;
			}
		}

		for (int i = start + 1; i < end; i++)
		{
			int value = values[i], j = i;

			if (values[j - 1] <= value)
				continue;

			do
			{
				values[j] = values[j - 1];
				j--;
			}
			while (j > start && values[j - 1] > value);

			values[j] = value;
		}
	}

	private static void heapSort(int[] values, int start, int end)
	{
		int length = end - start;
		for (int i = length / 2 - 1; i >= 0; i--)
			siftDown(values, start, i, length);

		for (int i = length - 1; i > 0; i--)
		{
			int value = values[start];
			values[start] = values[start + i];
			values[start + i] = value;
			siftDown(values, start, 0, i);
		}
	}

	private static void siftDown(int[] values, int start, int index, int length)
	{
		int value = values[start + index];
		while (index < length / 2)
		{
			int child = index * 2 + 1;

			if (child + 1 < length && values[start + child] < values[start + child + 1])
				child++;

			if (values[start + child] <= value)
				break;

			values[start + index] = values[start + child];
			index = child;
		}

		values[start + index] = value;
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
	static int compare(Object first, Object second, Comparator comparator)
	{
		if (comparator != null)
			return comparator.compare(first, second);

		if (first == null || second == null)
			throw new NullPointerException("Missing value");

		return ((Comparable) first).compareTo(second);
	}

	public static boolean equals(boolean[] first, boolean[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i])
				return false;

		return true;
	}

	public static boolean equals(byte[] first, byte[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i])
				return false;

		return true;
	}

	public static boolean equals(short[] first, short[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i])
				return false;

		return true;
	}

	public static boolean equals(char[] first, char[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i])
				return false;

		return true;
	}

	public static boolean equals(int[] first, int[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i])
				return false;

		return true;
	}

	public static boolean equals(long[] first, long[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i])
				return false;

		return true;
	}

	public static boolean equals(float[] first, float[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (Float.floatToIntBits(first[i]) != Float.floatToIntBits(second[i]))
				return false;

		return true;
	}

	public static boolean equals(double[] first, double[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (Double.doubleToLongBits(first[i]) != Double.doubleToLongBits(second[i]))
				return false;

		return true;
	}

	public static boolean equals(Object[] first, Object[] second)
	{
		if (first == second)
			return true;

		if (first == null || second == null || first.length != second.length)
			return false;

		for (int i = 0; i < first.length; i++)
			if (first[i] != second[i] && (first[i] == null || !first[i].equals(second[i])))
				return false;

		return true;
	}

	public static String toString(boolean[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(byte[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(short[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(char[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(int[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(long[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(float[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(double[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}

	public static String toString(Object[] values)
	{
		if (values == null)
			return "null";

		if (values.length == 0)
			return "[]";

		StringBuilder result = new StringBuilder();
		result.append('[');
		result.append(values[0]);

		for (int i = 1; i < values.length; i++)
		{
			result.append(", ");
			result.append(values[i]);
		}

		return result.append(']').toString();
	}
}

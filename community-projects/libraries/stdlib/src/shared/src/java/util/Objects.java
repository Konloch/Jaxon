package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public final class Objects
{
	private Objects()
	{
	}

	public static boolean isNull(Object value)
	{
		return value == null;
	}

	public static boolean nonNull(Object value)
	{
		return value != null;
	}

	public static <T> T requireNonNull(T value)
	{
		if (value == null)
			throw new NullPointerException();

		return value;
	}

	public static <T> T requireNonNull(T value, String message)
	{
		if (value == null)
			throw new NullPointerException(message);

		return value;
	}

	public static <T> T requireNonNullElse(T value, T defaultValue)
	{
		return value != null ? value : requireNonNull(defaultValue, "defaultObj");
	}

	public static boolean equals(Object first, Object second)
	{
		return first == second || first != null && first.equals(second);
	}

	public static boolean deepEquals(Object first, Object second)
	{
		if (first == second)
			return true;

		if (first == null || second == null)
			return false;

		if (first instanceof Object[] && second instanceof Object[])
		{
			Object[] left = (Object[]) first;
			Object[] right = (Object[]) second;

			if (left.length != right.length)
				return false;

			for (int i = 0; i < left.length; i++)
				if (!deepEquals(left[i], right[i]))
					return false;

			return true;
		}

		if (first instanceof int[] && second instanceof int[])
			return Arrays.equals((int[]) first, (int[]) second);

		if (first instanceof byte[] && second instanceof byte[])
			return Arrays.equals((byte[]) first, (byte[]) second);

		if (first instanceof char[] && second instanceof char[])
			return Arrays.equals((char[]) first, (char[]) second);

		if (first instanceof short[] && second instanceof short[])
			return Arrays.equals((short[]) first, (short[]) second);

		if (first instanceof long[] && second instanceof long[])
			return Arrays.equals((long[]) first, (long[]) second);

		if (first instanceof boolean[] && second instanceof boolean[])
			return Arrays.equals((boolean[]) first, (boolean[]) second);

		if (first instanceof float[] && second instanceof float[])
			return Arrays.equals((float[]) first, (float[]) second);

		if (first instanceof double[] && second instanceof double[])
			return Arrays.equals((double[]) first, (double[]) second);

		return first.equals(second);
	}

	public static <T> int compare(T first, T second, Comparator<? super T> comparator)
	{
		return first == second ? 0 : comparator.compare(first, second);
	}

	public static int hashCode(Object value)
	{
		return value == null ? 0 : value.hashCode();
	}

	public static int hash(Object... values)
	{
		if (values == null)
			return 0;

		int result = 1;
		for (int i = 0; i < values.length; i++)
			result = 31 * result + hashCode(values[i]);

		return result;
	}

	public static String toString(Object value)
	{
		return value == null ? "null" : value.toString();
	}

	public static String toString(Object value, String nullDefault)
	{
		return value == null ? nullDefault : value.toString();
	}

	public static int checkIndex(int index, int length)
	{
		if (index < 0 || index >= length)
			throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + length);

		return index;
	}

	public static int checkFromToIndex(int fromIndex, int toIndex, int length)
	{
		if (fromIndex < 0 || toIndex < fromIndex || toIndex > length)
			throw new IndexOutOfBoundsException("Range [" + fromIndex + ", " + toIndex + ") out of bounds for length " + length);

		return fromIndex;
	}

	public static int checkFromIndexSize(int fromIndex, int size, int length)
	{
		if (fromIndex < 0 || size < 0 || length < 0 || fromIndex > length - size)
			throw new IndexOutOfBoundsException("Range [" + fromIndex + ", " + fromIndex + " + " + size + ") out of bounds for length " + length);

		return fromIndex;
	}

	public static long checkIndex(long index, long length)
	{
		if (index < 0 || index >= length)
			throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + length);

		return index;
	}

	public static long checkFromToIndex(long fromIndex, long toIndex, long length)
	{
		if (fromIndex < 0 || toIndex < fromIndex || toIndex > length)
			throw new IndexOutOfBoundsException("Range [" + fromIndex + ", " + toIndex + ") out of bounds for length " + length);

		return fromIndex;
	}

	public static long checkFromIndexSize(long fromIndex, long size, long length)
	{
		if (fromIndex < 0 || size < 0 || length < 0 || fromIndex > length - size)
			throw new IndexOutOfBoundsException("Range [" + fromIndex + ", " + fromIndex + " + " + size + ") out of bounds for length " + length);

		return fromIndex;
	}
}

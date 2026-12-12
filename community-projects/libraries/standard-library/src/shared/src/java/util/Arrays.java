package java.util;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Arrays
{
	public static String[] copyOf(String[] source, int length)
	{
		String[] copy = new String[length];
		for (int i = 0; i < length && i < source.length; i++)
			copy[i] = source[i];

		return copy;
	}

	public static int[] copyOf(int[] source, int length)
	{
		int[] copy = new int[length];
		java.lang.Arrays.copy(source, 0, copy, 0, Math.min(source.length, length));

		return copy;
	}

	public static byte[] copyOf(byte[] source, int length)
	{
		byte[] copy = new byte[length];
		java.lang.Arrays.copy(source, 0, copy, 0, Math.min(source.length, length));

		return copy;
	}

	public static void sort(int[] values)
	{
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
}

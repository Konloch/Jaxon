package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class BitSet implements Cloneable
{
	private long[] words;
	private int used;
	private boolean fixedSize;

	public BitSet()
	{
		words = new long[1];
	}

	public BitSet(int bits)
	{
		if (bits < 0)
			throw new NegativeArraySizeException();

		words = new long[(bits + 63) >>> 6];
		fixedSize = true;
	}

	private BitSet(long[] words, int used)
	{
		this.words = words;
		this.used = used;
	}

	public static BitSet valueOf(long[] values)
	{
		if (values == null)
			throw new NullPointerException("Missing words");

		int length = values.length;
		while (length > 0 && values[length - 1] == 0)
			length--;

		return new BitSet(java.lang.Arrays.clone(values, 0, 0, length), length);
	}

	public static BitSet valueOf(byte[] values)
	{
		if (values == null)
			throw new NullPointerException("Missing bytes");

		int length = values.length;
		while (length > 0 && values[length - 1] == 0)
			length--;

		long[] words = new long[(length + 7) >>> 3];
		for (int i = 0; i < length; i++)
			words[i >>> 3] |= (values[i] & 255L) << ((i & 7) << 3);

		return new BitSet(words, words.length);
	}

	public long[] toLongArray()
	{
		return java.lang.Arrays.clone(words, 0, 0, used);
	}

	public byte[] toByteArray()
	{
		byte[] bytes = new byte[(length() + 7) >>> 3];
		for (int i = 0; i < bytes.length; i++)
			bytes[i] = (byte) (words[i >>> 3] >>> ((i & 7) << 3));

		return bytes;
	}

	private void expand(int length)
	{
		if (length <= used)
			return;

		if (length > words.length)
		{
			int capacity = words.length * 2;
			long[] expanded = new long[capacity < length ? length : capacity];
			java.lang.Arrays.copy(words, 0, expanded, 0, used);
			words = expanded;
			fixedSize = false;
		}

		used = length;
	}

	private void trim()
	{
		while (used > 0 && words[used - 1] == 0)
			used--;
	}

	private static void checkRange(int fromIndex, int toIndex)
	{
		if (fromIndex < 0 || fromIndex > toIndex)
			throw new IndexOutOfBoundsException("Invalid bit range");
	}

	private static int wordIndex(int index)
	{
		if (index < 0)
			throw new IndexOutOfBoundsException("Negative bit index");

		return index >>> 6;
	}

	public int size()
	{
		return words.length << 6;
	}

	public int length()
	{
		return used == 0 ? 0 : (used << 6) - Long.numberOfLeadingZeros(words[used - 1]);
	}

	public int cardinality()
	{
		int count = 0;
		for (int i = 0; i < used; i++)
			count += Long.bitCount(words[i]);

		return count;
	}

	public boolean isEmpty()
	{
		return used == 0;
	}

	public boolean get(int index)
	{
		int word = wordIndex(index);
		return word < used && (words[word] & 1L << (index & 63)) != 0;
	}

	public BitSet get(int fromIndex, int toIndex)
	{
		checkRange(fromIndex, toIndex);

		int length = length();
		if (length >= 0 && toIndex > length)
			toIndex = length;

		if (fromIndex >= toIndex)
			return new BitSet(0);

		int bits = toIndex - fromIndex;
		BitSet result = new BitSet(bits);
		result.used = result.words.length;
		int start = fromIndex >>> 6, offset = fromIndex & 63;

		if (offset == 0)
			java.lang.Arrays.copy(words, start, result.words, 0, result.used);
		else
		{
			for (int i = 0; i < result.used; i++)
			{
				long word = words[start + i] >>> offset;
				if (start + i + 1 < used)
					word |= words[start + i + 1] << (64 - offset);

				result.words[i] = word;
			}
		}

		result.words[result.used - 1] &= -1L >>> (-bits & 63);
		result.trim();
		return result;
	}

	public void set(int index)
	{
		int word = wordIndex(index);
		expand(word + 1);
		words[word] |= 1L << (index & 63);
	}

	public void set(int index, boolean value)
	{
		if (value)
			set(index);
		else
			clear(index);
	}

	public void set(int fromIndex, int toIndex, boolean value)
	{
		if (value)
			set(fromIndex, toIndex);
		else
			clear(fromIndex, toIndex);
	}

	public void set(int fromIndex, int toIndex)
	{
		checkRange(fromIndex, toIndex);

		if (fromIndex == toIndex)
			return;

		int first = fromIndex >>> 6, last = (toIndex - 1) >>> 6;
		long low = -1L << (fromIndex & 63), high = -1L >>> (-toIndex & 63);
		expand(last + 1);

		if (first == last)
			words[first] |= low & high;
		else
		{
			words[first] |= low;
			for (int i = first + 1; i < last; i++)
				words[i] = -1L;

			words[last] |= high;
		}
	}

	public void clear()
	{
		while (used > 0)
			words[--used] = 0;
	}

	public void clear(int index)
	{
		int word = wordIndex(index);
		if (word >= used)
			return;

		words[word] &= ~(1L << (index & 63));
		trim();
	}

	public void clear(int fromIndex, int toIndex)
	{
		checkRange(fromIndex, toIndex);

		int first = fromIndex >>> 6;
		if (fromIndex == toIndex || first >= used)
			return;

		int last = (toIndex - 1) >>> 6;
		long low = -1L << (fromIndex & 63), high = -1L >>> (-toIndex & 63);

		if (last >= used)
		{
			last = used - 1;
			high = -1L;
		}

		if (first == last)
			words[first] &= ~(low & high);
		else
		{
			words[first] &= ~low;
			for (int i = first + 1; i < last; i++)
				words[i] = 0;

			words[last] &= ~high;
		}

		trim();
	}

	public void flip(int index)
	{
		int word = wordIndex(index);
		expand(word + 1);
		words[word] ^= 1L << (index & 63);
		trim();
	}

	public void flip(int fromIndex, int toIndex)
	{
		checkRange(fromIndex, toIndex);

		if (fromIndex == toIndex)
			return;

		int first = fromIndex >>> 6, last = (toIndex - 1) >>> 6;
		long low = -1L << (fromIndex & 63), high = -1L >>> (-toIndex & 63);
		expand(last + 1);

		if (first == last)
			words[first] ^= low & high;
		else
		{
			words[first] ^= low;
			for (int i = first + 1; i < last; i++)
				words[i] = ~words[i];

			words[last] ^= high;
		}

		trim();
	}

	public int nextSetBit(int fromIndex)
	{
		return nextBit(fromIndex, 0L);
	}

	public int nextClearBit(int fromIndex)
	{
		return nextBit(fromIndex, -1L);
	}

	private int nextBit(int fromIndex, long invert)
	{
		int word = wordIndex(fromIndex);
		if (word >= used)
			return invert == 0 ? -1 : fromIndex;

		long bits = (words[word] ^ invert) & (-1L << (fromIndex & 63));
		while (bits == 0)
		{
			if (++word == used)
				return invert == 0 ? -1 : used << 6;

			bits = words[word] ^ invert;
		}

		return (word << 6) + Long.numberOfTrailingZeros(bits);
	}

	public int previousSetBit(int fromIndex)
	{
		return previousBit(fromIndex, 0L);
	}

	public int previousClearBit(int fromIndex)
	{
		return previousBit(fromIndex, -1L);
	}

	private int previousBit(int fromIndex, long invert)
	{
		if (fromIndex == -1)
			return -1;

		int word = wordIndex(fromIndex);
		if (word >= used)
			return invert == 0 ? length() - 1 : fromIndex;

		long bits = (words[word] ^ invert) & (-1L >>> (63 - (fromIndex & 63)));
		while (bits == 0)
		{
			if (--word < 0)
				return -1;

			bits = words[word] ^ invert;
		}

		return (word << 6) + 63 - Long.numberOfLeadingZeros(bits);
	}

	public boolean intersects(BitSet other)
	{
		if (other == null)
			throw new NullPointerException("Missing bit set");

		int length = used < other.used ? used : other.used;
		for (int i = 0; i < length; i++)
			if ((words[i] & other.words[i]) != 0)
				return true;

		return false;
	}

	public void and(BitSet other)
	{
		if (other == null)
			throw new NullPointerException("Missing bit set");

		while (used > other.used)
			words[--used] = 0;

		for (int i = 0; i < used; i++)
			words[i] &= other.words[i];

		trim();
	}

	public void andNot(BitSet other)
	{
		if (other == null)
			throw new NullPointerException("Missing bit set");

		int length = used < other.used ? used : other.used;
		for (int i = 0; i < length; i++)
			words[i] &= ~other.words[i];

		trim();
	}

	public void or(BitSet other)
	{
		if (other == null)
			throw new NullPointerException("Missing bit set");

		expand(other.used);

		for (int i = 0; i < other.used; i++)
			words[i] |= other.words[i];
	}

	public void xor(BitSet other)
	{
		if (other == null)
			throw new NullPointerException("Missing bit set");

		expand(other.used);

		for (int i = 0; i < other.used; i++)
			words[i] ^= other.words[i];

		trim();
	}

	public Object clone()
	{
		if (!fixedSize && used < words.length)
			words = toLongArray();

		BitSet copy = new BitSet(java.lang.Arrays.clone(words), used);
		copy.fixedSize = fixedSize;
		return copy;
	}

	@Override
	public boolean equals(Object other)
	{
		if (other == this)
			return true;

		if (!(other instanceof BitSet))
			return false;

		BitSet bits = (BitSet) other;
		if (used != bits.used)
			return false;

		for (int i = 0; i < used; i++)
			if (words[i] != bits.words[i])
				return false;

		return true;
	}

	@Override
	public int hashCode()
	{
		long hash = 1234L;
		for (int i = 0; i < used; i++)
			hash ^= words[i] * (i + 1);

		return Long.hashCode(hash);
	}

	@Override
	public String toString()
	{
		StringBuilder result = new StringBuilder();
		result.append('{');
		for (int i = nextSetBit(0); i >= 0; i = nextSetBit(i + 1))
		{
			if (result.length() > 1)
				result.append(", ");

			result.append(i);

			if (i == Integer.MAX_VALUE)
				break;
		}

		return result.append('}').toString();
	}
}

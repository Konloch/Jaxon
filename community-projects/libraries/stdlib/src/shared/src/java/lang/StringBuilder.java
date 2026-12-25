package java.lang;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class StringBuilder implements CharSequence, Comparable<StringBuilder>
{
	private char[] value;
	private int count;
	
	//constructor initializes with a default capacity
	public StringBuilder()
	{
		this(16);
	}
	
	public StringBuilder(Object a)
	{
		this();
		append(a.toString());
	}

	public StringBuilder(String str)
	{
		if (str == null)
			throw new NullPointerException();

		value = new char[str.length() + 16];
		append(str);
	}

	public StringBuilder(CharSequence str)
	{
		if (str == null)
			throw new NullPointerException();

		value = new char[str.length() + 16];
		append(str);
	}
	
	public StringBuilder(int capacity)
	{
		if (capacity < 0)
			throw new NegativeArraySizeException(String.valueOf(capacity));

		value = new char[capacity];
		count = 0;
	}
	
	@Override
	public int length()
	{
		return count;
	}

	public boolean isEmpty()
	{
		return count == 0;
	}

	public int capacity()
	{
		return value.length;
	}

	public void trimToSize()
	{
		if (count < value.length)
			value = Arrays.clone(value, 0, 0, count);
	}

	public void setLength(int length)
	{
		if (length < 0)
			throw new IndexOutOfBoundsException("Negative length");

		ensureCapacity(length);
		for (int i = count; i < length; i++)
			value[i] = 0;

		count = length;
	}

	@Override
	public char charAt(int index)
	{
		if (index < 0 || index >= count)
			throw new IndexOutOfBoundsException("Invalid character index");

		return value[index];
	}

	public int codePointAt(int index)
	{
		char first = charAt(index);

		if (index + 1 < count && Character.isSurrogatePair(first, value[index + 1]))
			return Character.toCodePoint(first, value[index + 1]);

		return first;
	}

	public int codePointBefore(int index)
	{
		char last = charAt(index - 1);

		if (index > 1 && Character.isSurrogatePair(value[index - 2], last))
			return Character.toCodePoint(value[index - 2], last);

		return last;
	}

	public int codePointCount(int start, int end)
	{
		checkRange(start, end, count);

		int length = end - start;
		for (int i = start; i < end - 1; i++)
		{
			if (Character.isSurrogatePair(value[i], value[i + 1]))
			{
				length--;
				i++;
			}
		}

		return length;
	}

	public int offsetByCodePoints(int index, int offset)
	{
		if (index < 0 || index > count)
			throw new IndexOutOfBoundsException("Invalid character index");

		while (offset > 0)
		{
			index += Character.charCount(codePointAt(index));
			offset--;
		}

		while (offset < 0)
		{
			index -= Character.charCount(codePointBefore(index));
			offset++;
		}

		return index;
	}

	public void setCharAt(int index, char c)
	{
		if (index < 0 || index >= count)
			throw new IndexOutOfBoundsException("Invalid character index");

		value[index] = c;
	}

	public void getChars(int start, int end, char[] dst, int offset)
	{
		checkRange(start, end, count);
		Arrays.copy(value, start, dst, offset, end - start);
	}

	private static void checkRange(int start, int end, int length)
	{
		if (start < 0 || start > end || end > length)
			throw new IndexOutOfBoundsException("Invalid character range");
	}

	private void reserve(int length)
	{
		if (length > Integer.MAX_VALUE - count)
			throw new OutOfMemoryError("StringBuilder too large");

		ensureCapacity(count + length);
	}

	public StringBuilder append(boolean b)
	{
		append(String.valueOf(b));
		return this;
	}

	public StringBuilder append(byte b)
	{
		append(String.valueOf(b));
		return this;
	}

	public StringBuilder append(short s)
	{
		append(String.valueOf(s));
		return this;
	}

	//append an int to the end of the builder
	public StringBuilder append(int i)
	{
		append(String.valueOf(i));
		return this;
	}
	
	public StringBuilder append(long l)
	{
		append(String.valueOf(l));
		return this;
	}

	public StringBuilder append(float f)
	{
		append(String.valueOf(f));
		return this;
	}

	public StringBuilder append(double d)
	{
		append(String.valueOf(d));
		return this;
	}

	//append an object to the end of the builder
	public StringBuilder append(Object o)
	{
		append(o == null ? "null" : o.toString());
		return this;
	}
	
	//append a string to the end of the builder
	public StringBuilder append(String str)
	{
		if (str == null)
			str = "null";
		
		int len = str.length();
		reserve(len);
		str.getChars(0, len, value, count);
		count += len;
		return this;
	}
	
	//append a character array to the end of the builder
	public StringBuilder append(char[] str)
	{
		if (str == null)
			throw new NullPointerException("Source array is null");

		return append(str, 0, str.length);
	}

	public StringBuilder append(char[] str, int offset, int len)
	{
		if (str == null)
			throw new NullPointerException("Source array is null");

		if (offset < 0 || len < 0 || offset > str.length - len)
			throw new IndexOutOfBoundsException("Invalid character range");

		reserve(len);
		Arrays.copy(str, offset, value, count, len);
		count += len;
		return this;
	}

	public StringBuilder append(CharSequence str)
	{
		if (str == null)
			return append("null");

		return append(str, 0, str.length());
	}

	public StringBuilder append(CharSequence str, int start, int end)
	{
		if (str == null)
			str = "null";

		checkRange(start, end, str.length());
		reserve(end - start);
		for (int i = start; i < end; i++)
			value[count + (i - start)] = str.charAt(i);

		count += end - start;
		return this;
	}

	public StringBuilder appendCodePoint(int codePoint)
	{
		if (!Character.isValidCodePoint(codePoint))
			throw new IllegalArgumentException("Invalid code point");

		if (codePoint < 0x10000)
			return append((char) codePoint);

		reserve(2);
		value[count++] = Character.highSurrogate(codePoint);
		value[count++] = Character.lowSurrogate(codePoint);
		return this;
	}

	//append a single character to the end of the builder
	public StringBuilder append(char c)
	{
		reserve(1);
		value[count++] = c;
		return this;
	}
	
	//ensure capacity of the underlying char array
	public void ensureCapacity(int minCapacity)
	{
		if (minCapacity > value.length)
		{
			int newCapacity = (value.length + 1) * 2;
			if (newCapacity < minCapacity)
				newCapacity = minCapacity;
			
			//expand the array and clone it
			char[] newValue = new char[newCapacity];
			Arrays.copy(value, 0, newValue, 0, count);
			value = newValue;
		}
	}
	
	private void moveTail(int start, int end, int length)
	{
		checkRange(start, end, count);

		int change = length - (end - start);
		if (change > 0)
			reserve(change);

		if (change != 0 && end < count)
			Arrays.copy(value, end, value, start + length, count - end);

		count += change;
	}

	public StringBuilder delete(int start, int end)
	{
		moveTail(start, Math.min(end, count), 0);
		return this;
	}

	public StringBuilder deleteCharAt(int index)
	{
		moveTail(index, index + 1, 0);
		return this;
	}

	public StringBuilder replace(int start, int end, String str)
	{
		if (str == null)
			throw new NullPointerException();

		moveTail(start, Math.min(end, count), str.length());
		str.getChars(0, str.length(), value, start);
		return this;
	}

	public StringBuilder insert(int index, String str)
	{
		if (str == null)
			str = "null";

		return replace(index, index, str);
	}

	public StringBuilder insert(int index, Object obj)
	{
		return insert(index, String.valueOf(obj));
	}

	public StringBuilder insert(int index, char c)
	{
		moveTail(index, index, 1);
		value[index] = c;
		return this;
	}

	public StringBuilder insert(int index, char[] str)
	{
		if (str == null)
			throw new NullPointerException("Source array is null");

		return insert(index, str, 0, str.length);
	}

	public StringBuilder insert(int index, char[] str, int offset, int length)
	{
		if (str == null)
			throw new NullPointerException("Source array is null");

		if (offset < 0 || length < 0 || offset > str.length - length)
			throw new IndexOutOfBoundsException("Invalid character range");

		moveTail(index, index, length);
		Arrays.copy(str, offset, value, index, length);
		return this;
	}

	public StringBuilder insert(int index, CharSequence str)
	{
		if (str == null)
			return insert(index, "null");

		return insert(index, str, 0, str.length());
	}

	public StringBuilder insert(int index, CharSequence str, int start, int end)
	{
		if (str == null)
			str = "null";

		checkRange(index, index, count);
		checkRange(start, end, str.length());

		// The source can be this builder.
		char[] chars = new char[end - start];
		for (int i = start; i < end; i++)
			chars[i - start] = str.charAt(i);

		return insert(index, chars);
	}

	public StringBuilder insert(int index, boolean b)
	{
		return insert(index, String.valueOf(b));
	}

	public StringBuilder insert(int index, int i)
	{
		return insert(index, String.valueOf(i));
	}

	public StringBuilder insert(int index, long l)
	{
		return insert(index, String.valueOf(l));
	}

	public StringBuilder insert(int index, float f)
	{
		return insert(index, String.valueOf(f));
	}

	public StringBuilder insert(int index, double d)
	{
		return insert(index, String.valueOf(d));
	}

	public StringBuilder reverse()
	{
		for (int i = 0; i < count / 2; i++)
		{
			int j = count - 1 - i;
			char c = value[i];
			value[i] = value[j];
			value[j] = c;
		}

		// Restore the order of each UTF-16 surrogate pair.
		for (int i = 1; i < count; i++)
		{
			if (Character.isSurrogatePair(value[i], value[i - 1]))
			{
				char c = value[i];
				value[i] = value[i - 1];
				value[i - 1] = c;
				i++;
			}
		}

		return this;
	}

	public String substring(int start)
	{
		return substring(start, count);
	}

	public String substring(int start, int end)
	{
		checkRange(start, end, count);
		return new String(value, start, end - start);
	}

	@Override
	public CharSequence subSequence(int start, int end)
	{
		return substring(start, end);
	}

	public int indexOf(String str)
	{
		return indexOf(str, 0);
	}

	public int indexOf(String str, int fromIndex)
	{
		if (str == null)
			throw new NullPointerException();

		int start = Math.max(0, fromIndex);
		int length = str.length();

		if (length == 0)
			return Math.min(start, count);

		for (int i = start; i <= count - length; i++)
			if (matches(i, str))
				return i;

		return -1;
	}

	public int lastIndexOf(String str)
	{
		return lastIndexOf(str, count);
	}

	public int lastIndexOf(String str, int fromIndex)
	{
		if (str == null)
			throw new NullPointerException();

		int start = Math.min(fromIndex, count - str.length());
		for (int i = start; i >= 0; i--)
			if (matches(i, str))
				return i;

		return -1;
	}

	private boolean matches(int index, String str)
	{
		for (int i = 0; i < str.count; i++)
			if (value[index + i] != str.value[i])
				return false;

		return true;
	}

	@Override
	public int compareTo(StringBuilder other)
	{
		if (other == null)
			throw new NullPointerException();

		int length = Math.min(count, other.count);
		for (int i = 0; i < length; i++)
			if (value[i] != other.value[i])
				return value[i] - other.value[i];

		return count - other.count;
	}

	//convert builder content to a String
	@Override
	public String toString()
	{
		return new String(value, 0, count);
	}
}

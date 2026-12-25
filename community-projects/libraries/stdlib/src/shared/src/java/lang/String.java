package java.lang;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import rte.UTF8;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class String implements Comparable<String>, CharSequence
{
	public char[] value;
	public int count;
	
	public String()
	{
		this.value = "".value;
	}
	
	public String(String src)
	{
		this(src.value, 0, src.count);
	}

	public String(byte[] src)
	{
		this(src, 0, src == null ? 0 : src.length);
	}

	public String(byte[] src, int srcPos, int length)
	{
		if(src == null)
			throw new NullPointerException("Source array is null");

		if(srcPos < 0 || length < 0 || srcPos > src.length - length)
			throw new IndexOutOfBoundsException("Invalid string range");

		this.value = new char[length];
		this.count = UTF8.decode(src, srcPos, srcPos + length, value, true);
	}
	
	public String(char[] src)
	{
		this(src, 0, src == null ? 0 : src.length);
	}
	
	public String(char[] src, int length)
	{
		this(src, 0, length);
	}
	
	public String(char[] src, int srcPos, int length)
	{
		if(src == null)
			throw new NullPointerException("Source array is null");

		if(srcPos < 0 || length < 0 || srcPos > src.length - length)
			throw new IndexOutOfBoundsException("Invalid string range");

		this.value = Arrays.clone(src, srcPos, 0, length);
		this.count = length;
	}
	
	public int length()
	{
		return count;
	}

	public boolean isEmpty()
	{
		return count == 0;
	}

	public String trim()
	{
		int start = 0;
		while (start < count && value[start] <= ' ')
			start++;

		int end = count;
		while (end > start && value[end - 1] <= ' ')
			end--;

		return start == 0 && end == count ? this : substring(start, end);
	}

	private int firstNonWhitespace()
	{
		int start = 0;
		while (start < count && Character.isWhitespace(value[start]))
			start++;

		return start;
	}

	private int trailingWhitespaceStart(int start)
	{
		int end = count;
		while (end > start && Character.isWhitespace(value[end - 1]))
			end--;

		return end;
	}

	public boolean isBlank()
	{
		return firstNonWhitespace() == count;
	}

	public String strip()
	{
		int start = firstNonWhitespace();
		int end = trailingWhitespaceStart(start);

		return start == 0 && end == count ? this : substring(start, end);
	}

	public String stripLeading()
	{
		int start = firstNonWhitespace();

		return start == 0 ? this : substring(start);
	}

	public String stripTrailing()
	{
		int end = trailingWhitespaceStart(0);

		return end == count ? this : substring(0, end);
	}

	public boolean contains(CharSequence sequence)
	{
		if (sequence == null)
			throw new NullPointerException();

		return indexOf(sequence.toString()) >= 0;
	}
	
	public boolean startsWith(String prefix)
	{
		return startsWith(prefix, 0);
	}

	public boolean startsWith(String prefix, int offset)
	{
		if (offset < 0)
			return false;

		if (prefix == null)
			throw new NullPointerException();

		int length = prefix.count;

		if (offset > count - length)
			return false;

		char[] source = value;
		char[] target = prefix.value;
		for (int i = 0; i < length; i++)
			if (source[offset + i] != target[i])
				return false;

		return true;
	}
	
	public boolean endsWith(String suffix)
	{
		if (suffix == null)
			throw new NullPointerException();

		return startsWith(suffix, count - suffix.count);
	}
	
	private static String fromOwnedChars(char[] chars)
	{
		String result = new String();
		result.value = chars;
		result.count = chars.length;

		return result;
	}

	public String concat(String str)
	{
		if (str == null)
			throw new NullPointerException();

		if (str.count == 0)
			return this;

		char[] newValue = new char[this.count + str.count];
		Arrays.copy(this.value, 0, newValue, 0, this.count);
		Arrays.copy(str.value, 0, newValue, this.count, str.count);

		return fromOwnedChars(newValue);
	}

	public String replace(char oldChar, char newChar)
	{
		if (oldChar == newChar || indexOf(oldChar) < 0)
			return this;

		char[] result = new char[count];
		for (int i = 0; i < count; i++)
			result[i] = value[i] == oldChar ? newChar : value[i];

		return fromOwnedChars(result);
	}

	public String repeat(int times)
	{
		if (times < 0)
			throw new IllegalArgumentException("Negative repeat count");

		if (times == 1)
			return this;

		if (count == 0 || times == 0)
			return "";

		if (times > Integer.MAX_VALUE / count)
			throw new OutOfMemoryError("Repeated string too large");

		int length = count * times;
		char[] result = new char[length];
		Arrays.copy(value, 0, result, 0, count);

		int copied = count;
		while (copied < length)
		{
			int next = Math.min(copied, length - copied);
			Arrays.copy(result, 0, result, copied, next);
			copied += next;
		}

		return fromOwnedChars(result);
	}

	public static String join(CharSequence delimiter, CharSequence... elements)
	{
		if (delimiter == null || elements == null)
			throw new NullPointerException();

		String separator = delimiter.toString();
		StringBuilder result = new StringBuilder();

		for (int i = 0; i < elements.length; i++)
		{
			if (i > 0)
				result.append(separator);

			result.append(String.valueOf(elements[i]));
		}

		return result.toString();
	}

	public static String join(CharSequence delimiter, Iterable<? extends CharSequence> elements)
	{
		if (delimiter == null || elements == null)
			throw new NullPointerException();

		String separator = delimiter.toString();
		StringBuilder result = new StringBuilder();
		Iterator<? extends CharSequence> iterator = elements.iterator();

		if (iterator.hasNext())
			result.append(String.valueOf(iterator.next()));

		while (iterator.hasNext())
		{
			result.append(separator);
			result.append(String.valueOf(iterator.next()));
		}

		return result.toString();
	}
	
	public char charAt(int index)
	{
		if (index < 0 || index >= this.count)
			throw new IndexOutOfBoundsException("Index Out Of Bounds: " + index + ", Length: " + this.count);
		
		return this.value[index];
	}

	public int codePointAt(int index)
	{
		char first = charAt(index);

		if (Character.isHighSurrogate(first) && index + 1 < count && Character.isLowSurrogate(value[index + 1]))
			return Character.toCodePoint(first, value[index + 1]);

		return first;
	}

	public int codePointBefore(int index)
	{
		char last = charAt(index - 1);

		if (Character.isLowSurrogate(last) && index > 1 && Character.isHighSurrogate(value[index - 2]))
			return Character.toCodePoint(value[index - 2], last);

		return last;
	}
	
	public int indexOf(String str)
	{
		return indexOf(str, 0);
	}

	public int indexOf(String str, int fromIndex)
	{
		if (str == null)
			throw new NullPointerException();

		if (fromIndex < 0)
			fromIndex = 0;

		int length = str.count;

		if (length == 0)
			return Math.min(fromIndex, count);

		int limit = count - length;

		if (fromIndex > limit)
			return -1;

		char[] source = value;
		char[] target = str.value;

		if (length == 1)
			return indexOf(target[0], fromIndex);

		// An overlapping match must align this window's last character with an earlier one.
		int last = length - 1;
		int mask = 0;
		for (int i = 0; i < last; i++)
			mask |= 1 << (target[i] & 31);

		char end = target[last];
		int i = fromIndex;
		while (i <= limit)
		{
			char ch = source[i + last];

			if (ch == end)
			{
				int j = 0;
				while (j < last && source[i + j] == target[j])
					j++;

				if (j == last)
					return i;
			}

			i += (mask & (1 << (ch & 31))) == 0 ? length : 1;
		}

		return -1;
	}
	
	public int indexOf(char ch)
	{
		return indexOf(ch, 0);
	}

	public int indexOf(int ch)
	{
		return indexOf(ch, 0);
	}

	public int indexOf(int ch, int fromIndex)
	{
		if (ch < 0 || ch > 0x10FFFF)
			return -1;

		if (fromIndex < 0)
			fromIndex = 0;

		char[] source = value;
		int limit = count;

		if (ch < 0x10000)
		{
			for (int i = fromIndex; i < limit; i++)
				if (source[i] == ch)
					return i;

			return -1;
		}

		char high = (char) (0xD800 + ((ch - 0x10000) >> 10));
		char low = (char) (0xDC00 + (ch & 0x3FF));
		limit--;
		for (int i = fromIndex; i < limit; i++)
			if (source[i] == high && source[i + 1] == low)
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

		int length = str.count;
		int start = Math.min(fromIndex, count - length);

		if (start < 0)
			return -1;

		if (length == 0)
			return start;

		char[] source = value;
		char[] target = str.value;

		if (length == 1)
			return lastIndexOf(target[0], start);

		// In reverse, only later characters can overlap the start of this window.
		int mask = -1;
		if (start >= length)
		{
			mask = 0;
			for (int i = 1; i < length; i++)
				mask |= 1 << (target[i] & 31);
		}

		char first = target[0];
		int i = start;
		while (i >= 0)
		{
			char ch = source[i];

			if (ch == first)
			{
				int j = length - 1;
				while (j > 0 && source[i + j] == target[j])
					j--;

				if (j == 0)
					return i;
			}

			i -= (mask & (1 << (ch & 31))) == 0 ? length : 1;
		}

		return -1;
	}
	
	public int lastIndexOf(char ch)
	{
		return lastIndexOf(ch, this.count - 1);
	}

	public int lastIndexOf(int ch)
	{
		return lastIndexOf(ch, this.count - 1);
	}

	public int lastIndexOf(int ch, int fromIndex)
	{
		if (ch < 0 || ch > 0x10FFFF)
			return -1;

		char[] source = value;

		if (ch < 0x10000)
		{
			for (int i = Math.min(fromIndex, this.count - 1); i >= 0; i--)
				if (source[i] == ch)
					return i;

			return -1;
		}

		char high = (char) (0xD800 + ((ch - 0x10000) >> 10));
		char low = (char) (0xDC00 + (ch & 0x3FF));
		for (int i = Math.min(fromIndex, this.count - 2); i >= 0; i--)
			if (source[i] == high && source[i + 1] == low)
				return i;
		
		return -1;
	}
	
	public String substring(int start)
	{
		if (start < 0 || start > this.count)
			throw new IndexOutOfBoundsException("Invalid start index: " + start);
		
		return new String(this.value, start, this.count - start);
	}

	@Override
	public CharSequence subSequence(int start, int end)
	{
		return substring(start, end);
	}
	
	public String substring(int start, int end)
	{
		if (start < 0 || start > this.count || end < start || end > this.count)
			throw new IndexOutOfBoundsException("Index Out Of Bounds: start=" + start + ", end=" + end);
		
		return new String(this.value, start, end - start);
	}
	
	public void getChars(int srcBegin, int srcEnd, char[] dst, int dstBegin)
	{
		if (srcBegin < 0 || srcEnd > count || srcBegin > srcEnd)
			throw new IndexOutOfBoundsException("Index Out Of Bounds: start=" + srcBegin + ", end=" + srcEnd);

		if (dst == null)
			throw new NullPointerException();

		if (dstBegin < 0 || dstBegin > dst.length - (srcEnd - srcBegin))
			throw new IndexOutOfBoundsException("Invalid destination range");

		int dstIndex = dstBegin;
		for (int i = srcBegin; i < srcEnd; i++)
			dst[dstIndex++] = value[i];
	}
	
	public static String valueOf(boolean value)
	{
		return value ? "true" : "false";
	}
	
	public static String valueOf(byte value)
	{
		return valueOf((long) value);
	}
	
	public static String valueOf(short value)
	{
		return valueOf((long) value);
	}

	public static String valueOf(char value)
	{
		String result = new String();
		result.value = new char[1];
		result.value[0] = value;
		result.count = 1;

		return result;
	}
	
	public static String valueOf(int value)
	{
		return valueOf((long) value);
	}
	
	public static String valueOf(long value)
	{
		if (value == 0)
			return "0";
		boolean negative = value < 0;
		if (!negative)
			value = -value;
		char[] digits = new char[20];
		int start = digits.length;
		while (value != 0)
		{
			digits[--start] = (char) ('0' - (value % 10));
			value /= 10;
		}
		if (negative)
			digits[--start] = '-';
		return new String(digits, start, digits.length - start);
	}
	
	public static String valueOf(float value)
	{
		return Float.toString(value);
	}

	public static String valueOf(double value)
	{
		return Double.toString(value);
	}

	public static String valueOf(char[] value)
	{
		return new String(value);
	}

	public static String valueOf(Object value)
	{
		return value == null ? "null" : value.toString();
	}
	
	@Override
	public int compareTo(String other)
	{
		if (other == null)
			throw new NullPointerException("Missing string");

		int length = Math.min(count, other.count);
		for (int i = 0; i < length; i++)
			if (value[i] != other.value[i])
				return value[i] - other.value[i];

		return count - other.count;
	}

	public boolean equals(Object o)
	{
		if (this == o)
			return true;
		if (!(o instanceof String))
			return false;
		
		String s = (String) o;
		
		if (count != s.count)
			return false;
		
		for (int i = 0; i < count; i++)
			if (value[i] != s.value[i])
				return false;
		
		return true;
	}

	public boolean equalsIgnoreCase(String other)
	{
		if (this == other)
			return true;

		if (other == null || count != other.count)
			return false;

		int i = 0;
		while (i < count)
		{
			int first = codePointAt(i);
			int second = other.codePointAt(i);
			i += Character.charCount(first);

			if (first == second)
				continue;

			int a = Character.toUpperCase(first);
			int b = Character.toUpperCase(second);

			if (a != b && Character.toLowerCase(a) != Character.toLowerCase(b))
				return false;
		}

		return true;
	}

	private boolean hasCasedLetter(int index, boolean forward)
	{
		while (forward ? index < count : index > 0)
		{
			int ch = forward ? codePointAt(index) : codePointBefore(index);

			if (Character.isUpperCase(ch) || Character.isLowerCase(ch))
				return true;

			if (ch != 0x27 && ch != 0x2019 && (ch < 0x300 || ch > 0x36F))
				return false;

			index += forward ? Character.charCount(ch) : -Character.charCount(ch);
		}

		return false;
	}

	public String toLowerCase()
	{
		StringBuilder result = null;
		int i = 0;
		while (i < count)
		{
			int ch = codePointAt(i);
			int lower = Character.toLowerCase(ch);

			// Greek capital sigma takes its final form at the end of a word.
			if (ch == 0x3A3 && hasCasedLetter(i, false) && !hasCasedLetter(i + 1, true))
				lower = 0x3C2;

			if (result == null && lower != ch)
			{
				result = new StringBuilder(count);
				result.append(value, 0, i);
			}

			if (result != null)
			{
				result.appendCodePoint(lower);

				if (ch == 0x130)
					result.append((char) 0x307);
			}

			i += Character.charCount(ch);
		}

		return result == null ? this : result.toString();
	}

	public String toUpperCase()
	{
		StringBuilder result = null;
		int i = 0;
		while (i < count)
		{
			int ch = codePointAt(i);
			String expansion = ch >= 0xDF ? upperCaseExpansion(ch) : null;
			int upper = Character.toUpperCase(ch);

			if (result == null && (upper != ch || expansion != null))
			{
				result = new StringBuilder(count);
				result.append(value, 0, i);
			}

			if (result != null)
			{
				if (expansion != null)
					result.append(expansion);
				else
					result.appendCodePoint(upper);
			}

			i += Character.charCount(ch);
		}

		return result == null ? this : result.toString();
	}

	// Unconditional Unicode uppercase mappings that expand to multiple characters.
	private static String upperCaseExpansion(int ch)
	{
		switch (ch)
		{
			case 0xDF:
				return "SS";
			case 0x149:
				return "\u02BCN";
			case 0x1F0:
				return "J\u030C";
			case 0x390:
			case 0x1FD3:
				return "\u0399\u0308\u0301";
			case 0x3B0:
			case 0x1FE3:
				return "\u03A5\u0308\u0301";
			case 0x587:
				return "\u0535\u0552";
			case 0x1E96:
				return "H\u0331";
			case 0x1E97:
				return "T\u0308";
			case 0x1E98:
				return "W\u030A";
			case 0x1E99:
				return "Y\u030A";
			case 0x1E9A:
				return "A\u02BE";
			case 0x1F50:
				return "\u03A5\u0313";
			case 0x1F52:
				return "\u03A5\u0313\u0300";
			case 0x1F54:
				return "\u03A5\u0313\u0301";
			case 0x1F56:
				return "\u03A5\u0313\u0342";
			case 0x1F80:
			case 0x1F88:
				return "\u1F08\u0399";
			case 0x1F81:
			case 0x1F89:
				return "\u1F09\u0399";
			case 0x1F82:
			case 0x1F8A:
				return "\u1F0A\u0399";
			case 0x1F83:
			case 0x1F8B:
				return "\u1F0B\u0399";
			case 0x1F84:
			case 0x1F8C:
				return "\u1F0C\u0399";
			case 0x1F85:
			case 0x1F8D:
				return "\u1F0D\u0399";
			case 0x1F86:
			case 0x1F8E:
				return "\u1F0E\u0399";
			case 0x1F87:
			case 0x1F8F:
				return "\u1F0F\u0399";
			case 0x1F90:
			case 0x1F98:
				return "\u1F28\u0399";
			case 0x1F91:
			case 0x1F99:
				return "\u1F29\u0399";
			case 0x1F92:
			case 0x1F9A:
				return "\u1F2A\u0399";
			case 0x1F93:
			case 0x1F9B:
				return "\u1F2B\u0399";
			case 0x1F94:
			case 0x1F9C:
				return "\u1F2C\u0399";
			case 0x1F95:
			case 0x1F9D:
				return "\u1F2D\u0399";
			case 0x1F96:
			case 0x1F9E:
				return "\u1F2E\u0399";
			case 0x1F97:
			case 0x1F9F:
				return "\u1F2F\u0399";
			case 0x1FA0:
			case 0x1FA8:
				return "\u1F68\u0399";
			case 0x1FA1:
			case 0x1FA9:
				return "\u1F69\u0399";
			case 0x1FA2:
			case 0x1FAA:
				return "\u1F6A\u0399";
			case 0x1FA3:
			case 0x1FAB:
				return "\u1F6B\u0399";
			case 0x1FA4:
			case 0x1FAC:
				return "\u1F6C\u0399";
			case 0x1FA5:
			case 0x1FAD:
				return "\u1F6D\u0399";
			case 0x1FA6:
			case 0x1FAE:
				return "\u1F6E\u0399";
			case 0x1FA7:
			case 0x1FAF:
				return "\u1F6F\u0399";
			case 0x1FB2:
				return "\u1FBA\u0399";
			case 0x1FB3:
			case 0x1FBC:
				return "\u0391\u0399";
			case 0x1FB4:
				return "\u0386\u0399";
			case 0x1FB6:
				return "\u0391\u0342";
			case 0x1FB7:
				return "\u0391\u0342\u0399";
			case 0x1FC2:
				return "\u1FCA\u0399";
			case 0x1FC3:
			case 0x1FCC:
				return "\u0397\u0399";
			case 0x1FC4:
				return "\u0389\u0399";
			case 0x1FC6:
				return "\u0397\u0342";
			case 0x1FC7:
				return "\u0397\u0342\u0399";
			case 0x1FD2:
				return "\u0399\u0308\u0300";
			case 0x1FD6:
				return "\u0399\u0342";
			case 0x1FD7:
				return "\u0399\u0308\u0342";
			case 0x1FE2:
				return "\u03A5\u0308\u0300";
			case 0x1FE4:
				return "\u03A1\u0313";
			case 0x1FE6:
				return "\u03A5\u0342";
			case 0x1FE7:
				return "\u03A5\u0308\u0342";
			case 0x1FF2:
				return "\u1FFA\u0399";
			case 0x1FF3:
			case 0x1FFC:
				return "\u03A9\u0399";
			case 0x1FF4:
				return "\u038F\u0399";
			case 0x1FF6:
				return "\u03A9\u0342";
			case 0x1FF7:
				return "\u03A9\u0342\u0399";
			case 0xFB00:
				return "FF";
			case 0xFB01:
				return "FI";
			case 0xFB02:
				return "FL";
			case 0xFB03:
				return "FFI";
			case 0xFB04:
				return "FFL";
			case 0xFB05:
			case 0xFB06:
				return "ST";
			case 0xFB13:
				return "\u0544\u0546";
			case 0xFB14:
				return "\u0544\u0535";
			case 0xFB15:
				return "\u0544\u053B";
			case 0xFB16:
				return "\u054E\u0546";
			case 0xFB17:
				return "\u0544\u053D";
		}

		return null;
	}
	
	public int hashCode()
	{
		int result = 0;
		for (int i = 0; i < count; i++)
			result = 31 * result + value[i];

		return result;
	}
	
	public String toString()
	{
		return this;
	}
	
	/**
	 * Default as UTF-8
	 *
	 * @return The String represented as a UTF-8 byte array
	 */
	public byte[] toByteArray()
	{
		return getBytes(StandardCharsets.UTF_8);
	}

	public byte[] getBytes(Charset charset)
	{
		if (charset == null)
			throw new NullPointerException("Charset is null");
		int size = 0;
		for (int i = 0; i < count; i++)
		{
			int c = value[i];
			if (c < 0x80)
				size++;
			else if (c < 0x800)
				size += 2;
			else if (c >= 0xD800 && c <= 0xDBFF && i + 1 < count && value[i + 1] >= 0xDC00 && value[i + 1] <= 0xDFFF)
			{
				size += 4;
				i++;
			}
			else
				size += c >= 0xD800 && c <= 0xDFFF ? 1 : 3;
		}

		byte[] result = new byte[size];
		int n = 0;
		for (int i = 0; i < count; i++)
		{
			int c = value[i];
			if (c >= 0xD800 && c <= 0xDBFF && i + 1 < count && value[i + 1] >= 0xDC00 && value[i + 1] <= 0xDFFF)
			{
				c = 0x10000 + ((c - 0xD800) << 10) + value[++i] - 0xDC00;
				result[n++] = (byte) (0xF0 | (c >> 18));
				result[n++] = (byte) (0x80 | ((c >> 12) & 63));
				result[n++] = (byte) (0x80 | ((c >> 6) & 63));
				result[n++] = (byte) (0x80 | (c & 63));
			}
			else if (c >= 0xD800 && c <= 0xDFFF)
				result[n++] = (byte) '?';
			else if (c < 0x80)
				result[n++] = (byte) c;
			else if (c < 0x800)
			{
				result[n++] = (byte) (0xC0 | (c >> 6));
				result[n++] = (byte) (0x80 | (c & 63));
			}
			else
			{
				result[n++] = (byte) (0xE0 | (c >> 12));
				result[n++] = (byte) (0x80 | ((c >> 6) & 63));
				result[n++] = (byte) (0x80 | (c & 63));
			}
		}
		return result;
	}
}

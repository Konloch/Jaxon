package java.lang;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class String
{
	public char[] value;
	public int count;
	
	public String()
	{
	
	}
	
	public String(byte[] src)
	{
		this.count = src.length;
		this.value = new char[count];
		
		//convert byte to char assuming ASCII
		for (int i = 0; i < count; i++)
			this.value[i] = (char) (src[i] & 0xFF);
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
	
	public boolean startsWith(String prefix)
	{
		if (prefix.count > this.count)
			return false;
		
		for (int i = 0; i < prefix.count; i++)
			if (this.value[i] != prefix.value[i])
				return false;
		
		return true;
	}
	
	public boolean endsWith(String suffix)
	{
		if (suffix.count > this.count)
			return false;
		
		for (int i = 0; i < suffix.count; i++)
			if (this.value[this.count - suffix.count + i] != suffix.value[i])
				return false;
		
		return true;
	}
	
	public String concat(String str)
	{
		char[] newValue = new char[this.count + str.count];
		if (this.count >= 0)
			Arrays.copy(this.value, 0, newValue, 0, this.count);
		
		if (str.count >= 0)
			Arrays.copy(str.value, 0, newValue, this.count, str.count);
		
		return new String(newValue);
	}

	public String replace(char oldChar, char newChar)
	{
		if (oldChar == newChar || indexOf(oldChar) < 0)
			return this;
		char[] result = new char[count];
		for (int i = 0; i < count; i++)
			result[i] = value[i] == oldChar ? newChar : value[i];
		return new String(result);
	}
	
	public char charAt(int index)
	{
		if (index < 0 || index >= this.count)
			throw new IndexOutOfBoundsException("Index Out Of Bounds: " + index + ", Length: " + this.count);
		
		return this.value[index];
	}
	
	public int indexOf(String str)
	{
		if (str.count > this.count)
			return -1;
		
		for (int i = 0; i <= this.count - str.count; i++)
		{
			int j;
			for (j = 0; j < str.count; j++)
				if (this.value[i + j] != str.value[j])
					break;
			
			if (j == str.count)
				return i;
		}
		
		return -1;
	}
	
	public int indexOf(char ch)
	{
		for (int i = 0; i < this.count; i++)
			if (this.value[i] == ch)
				return i;
		
		return -1;
	}
	
	public int lastIndexOf(String str)
	{
		if (str.count > this.count)
			return -1;
		
		for (int i = this.count - str.count; i >= 0; i--)
		{
			int j;
			for (j = 0; j < str.count; j++)
				if (this.value[i + j] != str.value[j])
					break;
			
			if (j == str.count)
				return i;
		}
		
		return -1;
	}
	
	public int lastIndexOf(char ch)
	{
		for (int i = this.count - 1; i >= 0; i--)
			if (this.value[i] == ch)
				return i;
		
		return -1;
	}
	
	public String substring(int start)
	{
		if (start < 0 || start > this.count)
			throw new IndexOutOfBoundsException("Invalid start index: " + start);
		
		return new String(this.value, start, this.count - start);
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

	public static String valueOf(Object value)
	{
		return value.toString();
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
	
	public int hashCode()
	{
		int result = 17;
		result = 31 * result + count;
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

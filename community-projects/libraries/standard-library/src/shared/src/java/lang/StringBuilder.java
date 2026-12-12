package java.lang;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class StringBuilder
{
	private char[] value;
	private int count;
	
	//constructor initializes with a default capacity
	public StringBuilder()
	{
		value = new char[16]; // Initial capacity
		count = 0;
	}
	
	public StringBuilder(Object a)
	{
		this();
		append(a.toString());
	}
	
	public StringBuilder(int a)
	{
		this();
		append(a);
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
		ensureCapacity(count + len);
		str.getChars(0, len, value, count);
		count += len;
		return this;
	}
	
	//append a single character to the end of the builder
	public StringBuilder append(char c)
	{
		ensureCapacity(count + 1);
		value[count++] = c;
		return this;
	}
	
	//ensure capacity of the underlying char array
	private void ensureCapacity(int minCapacity)
	{
		if (minCapacity > value.length)
		{
			int newCapacity = (value.length + 1) * 2;
			
			//overflow check
			if (newCapacity < 0)
				throw new OutOfMemoryError("Out of memory: " + newCapacity);
			
			while (newCapacity < minCapacity)
			{
				//double the capacity
				newCapacity = (newCapacity + 1) * 2;
				
				//overflow check
				if (newCapacity < 0)
					throw new OutOfMemoryError("Out of memory: " + newCapacity);
			}
			
			//expand the array and clone it
			char[] newValue = new char[newCapacity];
			Arrays.copy(value, 0, newValue, 0, count);
			value = newValue;
		}
	}
	
	//convert builder content to a String
	public String toString()
	{
		return new String(value, 0, count);
	}
}

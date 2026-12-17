package java.util;

import java.io.IOException;
import java.io.InputStream;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class Properties extends HashMap<Object, Object>
{
	protected Properties defaults;

	public Properties()
	{
	}

	public Properties(Properties defaults)
	{
		this.defaults = defaults;
	}

	public Properties(int initialCapacity)
	{
		super(initialCapacity);
	}

	@Override
	public Object put(Object key, Object value)
	{
		if (key == null || value == null)
			throw new NullPointerException("Missing property key or value");

		return super.put(key, value);
	}

	@Override
	public Object putIfAbsent(Object key, Object value)
	{
		if (key == null || value == null)
			throw new NullPointerException("Missing property key or value");

		return super.putIfAbsent(key, value);
	}

	public Object setProperty(String key, String value)
	{
		return put(key, value);
	}

	public String getProperty(String key)
	{
		return getProperty(key, null);
	}

	public String getProperty(String key, String defaultValue)
	{
		if (key == null)
			throw new NullPointerException("Missing property key");

		for (Properties source = this; source != null; source = source.defaults)
		{
			Object value = source.get(key);
			if (value instanceof String)
				return (String) value;
		}

		return defaultValue;
	}

	public Set<String> stringPropertyNames()
	{
		Names names = new Names();
		for (Properties source = this; source != null; source = source.defaults)
		{
			Iterator<Map.Entry<Object, Object>> iterator = source.entrySet().iterator();
			while (iterator.hasNext())
			{
				Map.Entry<Object, Object> entry = iterator.next();
				if (entry.getKey() instanceof String && entry.getValue() instanceof String)
					names.keys.add((String) entry.getKey());
			}
		}

		return names;
	}

	private static class Names extends AbstractSet<String>
	{
		final HashSet<String> keys = new HashSet<String>();

		@Override
		public int size()
		{
			return keys.size();
		}

		@Override
		public boolean contains(Object key)
		{
			return keys.contains(key);
		}

		@Override
		public Iterator<String> iterator()
		{
			return new NameIterator(keys.iterator());
		}
	}

	private static class NameIterator implements Iterator<String>
	{
		private final Iterator<String> keys;

		NameIterator(Iterator<String> keys)
		{
			this.keys = keys;
		}

		@Override
		public boolean hasNext()
		{
			return keys.hasNext();
		}

		@Override
		public String next()
		{
			return keys.next();
		}

		@Override
		public void remove()
		{
			throw new UnsupportedOperationException("Read-only property names");
		}
	}

	private static boolean space(char c)
	{
		return c == ' ' || c == '\t' || c == '\f';
	}

	public void load(InputStream input) throws IOException
	{
		if (input == null)
			throw new NullPointerException("Missing property input");

		byte[] buffer = new byte[4096];
		StringBuilder line = new StringBuilder();
		boolean comment = false, leading = true, escaped = false, skipLF = false;
		int count;
		while ((count = input.read(buffer)) > 0)
		{
			for (int i = 0; i < count; i++)
			{
				// The stream form of a properties file uses ISO-8859-1.
				char c = (char) (buffer[i] & 255);
				if (skipLF)
				{
					skipLF = false;
					if (c == '\n')
						continue;
				}

				if (c == '\r' || c == '\n')
				{
					skipLF = c == '\r';
					leading = true;
					comment = false;

					if (escaped)
					{
						line.setLength(line.length() - 1);
						escaped = false;
					}
					else if (line.length() > 0)
					{
						parse(line);
						line.setLength(0);
					}

					continue;
				}

				if (comment || leading && space(c))
					continue;

				if (line.length() == 0 && (c == '#' || c == '!'))
				{
					comment = true;
					continue;
				}

				leading = false;
				escaped = c == '\\' && !escaped;
				line.append(c);
			}
		}

		if (line.length() > 0)
		{
			if (escaped)
				line.setLength(line.length() - 1);

			parse(line);
		}
	}

	private void parse(StringBuilder line)
	{
		int end = 0;
		while (end < line.length())
		{
			char c = line.charAt(end);
			if (space(c) || c == '=' || c == ':')
				break;

			end += c == '\\' ? 2 : 1;
		}

		int start = end;
		while (start < line.length() && space(line.charAt(start)))
			start++;

		if (start < line.length() && (line.charAt(start) == '=' || line.charAt(start) == ':'))
			start++;

		while (start < line.length() && space(line.charAt(start)))
			start++;

		setProperty(decode(line, 0, end), decode(line, start, line.length()));
	}

	private static String decode(StringBuilder line, int start, int end)
	{
		StringBuilder result = new StringBuilder(end - start);
		for (int i = start; i < end; i++)
		{
			char c = line.charAt(i);
			if (c == '\\')
			{
				c = line.charAt(++i);
				if (c == 'u')
				{
					if (end - i <= 4)
						throw new IllegalArgumentException("Incomplete Unicode escape");

					int value = 0;
					for (int j = 0; j < 4; j++)
					{
						char digit = line.charAt(++i);
						value <<= 4;

						if (digit >= '0' && digit <= '9')
							value += digit - '0';
						else if (digit >= 'a' && digit <= 'f')
							value += digit - 'a' + 10;
						else if (digit >= 'A' && digit <= 'F')
							value += digit - 'A' + 10;
						else
							throw new IllegalArgumentException("Invalid Unicode escape");
					}

					c = (char) value;
				}
				else if (c == 't')
					c = '\t';
				else if (c == 'n')
					c = '\n';
				else if (c == 'r')
					c = '\r';
				else if (c == 'f')
					c = '\f';
			}

			result.append(c);
		}

		return result.toString();
	}
}

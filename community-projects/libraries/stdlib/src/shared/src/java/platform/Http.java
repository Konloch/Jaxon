package java.platform;

import java.net.*;
import java.io.IOException;
import java.util.ArrayList;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface Http
{
	HttpResponse open(URL url, int connectTimeout, int readTimeout, Headers headers) throws IOException;

	// Keep repeated fields in wire order. Field names are ASCII tokens.
	public static final class Headers
	{
		private final ArrayList<String> names = new ArrayList<>();
		private final ArrayList<String> values = new ArrayList<>();

		private static boolean matches(String name, String key)
		{
			if (name.length() != key.length())
				return false;

			for (int i = 0; i < name.length(); i++)
			{
				char a = name.charAt(i), b = key.charAt(i);
				if (a >= 'A' && a <= 'Z')
					a = (char) (a + 32);

				if (b >= 'A' && b <= 'Z')
					b = (char) (b + 32);

				if (a != b)
					return false;
			}

			return true;
		}

		private static void check(String name, String value)
		{
			if (name == null || value == null)
				throw new NullPointerException();

			if (name.length() == 0)
				throw new IllegalArgumentException("Empty HTTP header name");

			for (int i = 0; i < name.length(); i++)
			{
				char c = name.charAt(i);
				if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')
					continue;

				if ("!#$%&'*+-.^_`|~".indexOf(c) < 0)
					throw new IllegalArgumentException("Invalid HTTP header name");
			}

			for (int i = 0; i < value.length(); i++)
			{
				char c = value.charAt(i);
				if (c < 32 && c != '\t' || c > 126)
					throw new IllegalArgumentException("Invalid HTTP header value");
			}
		}

		public void set(String name, String value)
		{
			check(name, value);

			for (int i = names.size() - 1; i >= 0; i--)
			{
				if (matches(names.get(i), name))
				{
					names.remove(i);
					values.remove(i);
				}
			}

			names.add(name);
			values.add(value);
		}

		public void add(String name, String value)
		{
			check(name, value);
			names.add(name);
			values.add(value);
		}

		void received(String name, String value)
		{
			names.add(name);
			values.add(value);
		}

		public String get(String name)
		{
			if (name == null)
				return null;

			for (int i = names.size() - 1; i >= 0; i--)
				if (matches(names.get(i), name))
					return values.get(i);

			return null;
		}

		public int size()
		{
			return names.size();
		}

		public String name(int index)
		{
			return names.get(index);
		}

		public String value(int index)
		{
			return values.get(index);
		}
	}
}

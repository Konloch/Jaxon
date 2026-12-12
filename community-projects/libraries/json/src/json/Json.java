package json;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A parsed JSON value. Object members retain their input order. Duplicate names
 * are rejected, including names that become equal after decoding escapes.
 *
 * @author Konloch
 * @since 12/10/2026
 */
public final class Json implements Iterable<Json>
{
	public static final int OBJECT = 1, ARRAY = 2, STRING = 3, NUMBER = 4, BOOLEAN = 5, NULL = 6;

	private final int type;
	private String text;
	private String key;
	private Json first, last, next;
	private int size;

	private Json(int type, String text)
	{
		this.type = type;
		this.text = text;
	}

	public static Json parse(String input)
	{
		if (input == null)
			throw new IllegalArgumentException("JSON input is null");

		Parser parser = new Parser(input);
		Json result = parser.value(0);

		parser.space();
		if (parser.position != input.length())
			throw parser.error("Unexpected trailing input");

		return result;
	}

	public int type()
	{
		return type;
	}

	public boolean isNull()
	{
		return type == NULL;
	}

	public int size()
	{
		if (type != OBJECT && type != ARRAY)
			throw new IllegalArgumentException("Expected a JSON object or array");

		return size;
	}

	/** Returns the object member name, or null for the root or an array element. */
	public String key()
	{
		return key;
	}

	@Override
	public Iterator<Json> iterator()
	{
		size();

		return new Cursor(first);
	}

	private static class Cursor implements Iterator<Json>
	{
		private Json child;

		private Cursor(Json first)
		{
			child = first;
		}

		@Override
		public boolean hasNext()
		{
			return child != null;
		}

		@Override
		public Json next()
		{
			if (child == null)
				throw new NoSuchElementException("End of JSON container");

			Json result = child;
			child = child.next;
			return result;
		}

		@Override
		public void remove()
		{
			throw new UnsupportedOperationException("Cannot remove a JSON value");
		}
	}

	/** Returns null for an absent member. A JSON null member returns a value. */
	public Json get(String name)
	{
		require(OBJECT);

		for (Json child = first; child != null; child = child.next)
			if (child.key.equals(name))
				return child;

		return null;
	}

	public Json get(int index)
	{
		require(ARRAY);

		return childAt(index);
	}

	public String keyAt(int index)
	{
		require(OBJECT);

		return childAt(index).key;
	}

	public String stringValue()
	{
		require(STRING);

		return text;
	}

	/** Returns the original number including its sign, fraction and exponent. */
	public String numberText()
	{
		require(NUMBER);

		return text;
	}

	public boolean booleanValue()
	{
		require(BOOLEAN);

		return text.equals("true");
	}

	private Json childAt(int index)
	{
		if (index < 0 || index >= size)
			throw new IndexOutOfBoundsException("JSON index out of range");

		Json child = first;
		for (int i = 0; i < index; i++)
			child = child.next;

		return child;
	}

	private void require(int expected)
	{
		if (type != expected)
			throw new IllegalArgumentException("Unexpected JSON value type");
	}

	private void add(Json child)
	{
		if (last == null)
			first = child;
		else
			last.next = child;

		last = child;
		size++;
	}

	private static class Parser
	{
		private final String input;
		private int position;

		private Parser(String input)
		{
			this.input = input;
		}

		private Json value(int depth)
		{
			space();
			char c = peek();

			if (c == '{' || c == '[')
			{
				if (depth == 128)
					throw error("JSON nesting exceeds 128 levels");

				return container(c == '{', depth + 1);
			}

			if (c == '"')
				return new Json(STRING, string());

			if (c == 't')
				return literal("true", BOOLEAN);
			if (c == 'f')
				return literal("false", BOOLEAN);
			if (c == 'n')
				return literal("null", NULL);

			if (c == '-' || digit(c))
				return number();

			throw error("Expected a JSON value");
		}

		private Json container(boolean object, int depth)
		{
			position++;
			Json result = new Json(object ? OBJECT : ARRAY, null);
			char end = object ? '}' : ']';

			space();
			if (take(end))
				return result;

			while (true)
			{
				String key = null;
				if (object)
				{
					if (peek() != '"')
						throw error("Expected an object member name");

					key = string();
					if (result.get(key) != null)
						throw error("Duplicate object member");

					space();
					if (!take(':'))
						throw error("Expected ':'");
				}

				Json child = value(depth);
				child.key = key;
				result.add(child);

				space();
				if (take(end))
					return result;

				if (!take(','))
					throw error("Expected ',' or end of container");

				space();
			}
		}

		private Json number()
		{
			int start = position;
			take('-');
			if (!take('0'))
				digits();

			if (take('.'))
				digits();

			if (take('e') || take('E'))
			{
				if (!take('+'))
					take('-');
				digits();
			}

			return new Json(NUMBER, input.substring(start, position));
		}

		private void digits()
		{
			if (!digit(peek()))
				throw error("Expected a digit");

			do
				position++;
			while (digit(peek()));
		}

		private static boolean digit(char c)
		{
			return c >= '0' && c <= '9';
		}

		private Json literal(String expected, int type)
		{
			for (int i = 0; i < expected.length(); i++)
				if (!take(expected.charAt(i)))
					throw error("Invalid JSON literal");

			return new Json(type, expected);
		}

		private String string()
		{
			position++;
			int start = position;
			StringBuilder value = null;

			while (position < input.length())
			{
				char c = input.charAt(position++);
				if (c == '"')
				{
					if (value == null)
						return input.substring(start, position - 1);

					return value.toString();
				}

				if (c < 32)
					throw error("Control character in JSON string");

				if (c == '\\')
				{
					if (value == null)
						value = new StringBuilder(input.substring(start, position - 1));
					c = escape();
				}

				if (value != null)
					value.append(c);
			}

			throw error("Unterminated JSON string");
		}

		private char escape()
		{
			if (position == input.length())
				throw error("Incomplete string escape");

			char c = input.charAt(position++);

			switch (c)
			{
				case '"':
				case '\\':
				case '/':
					return c;
				case 'b': return 8;
				case 'f': return 12;
				case 'n': return '\n';
				case 'r': return '\r';
				case 't': return '\t';
				case 'u':
					int code = 0;
					for (int i = 0; i < 4; i++)
					{
						char hex = peek();
						if (digit(hex))
							code = code * 16 + hex - '0';
						else if (hex >= 'a' && hex <= 'f')
							code = code * 16 + hex - 'a' + 10;
						else if (hex >= 'A' && hex <= 'F')
							code = code * 16 + hex - 'A' + 10;
						else
							throw error("Expected four hexadecimal digits");

						position++;
					}

					return (char) code;
			}

			throw error("Unknown string escape");
		}

		private char peek()
		{
			return position < input.length() ? input.charAt(position) : (char) 0;
		}

		private boolean take(char c)
		{
			if (peek() != c)
				return false;

			position++;
			return true;
		}

		private void space()
		{
			while (position < input.length())
			{
				char c = input.charAt(position);
				if (c != ' ' && c != '\t' && c != '\r' && c != '\n')
					return;

				position++;
			}
		}

		private IllegalArgumentException error(String message)
		{
			return new IllegalArgumentException(message + " at position " + position);
		}
	}
}

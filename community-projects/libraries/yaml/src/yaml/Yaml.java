package yaml;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A value from the single-line scalars, mappings and sequences used in Jaxon manifests.
 *
 * @author Konloch
 * @since 12/10/2026
 */
public class Yaml implements Iterable<Yaml>
{
	public static final int MAPPING = 1;
	public static final int SEQUENCE = 2;
	public static final int STRING = 3;
	public static final int BOOLEAN = 4;
	public static final int NULL = 5;

	private final int type;
	private final String value;
	private String key;
	private Yaml first;
	private Yaml last;
	private Yaml next;
	private int size;
	private int startOffset, endOffset;

	private Yaml(int type, String value)
	{
		this.type = type;
		this.value = value;
	}

	public static Yaml parse(String input)
	{
		if(input == null)
			throw new IllegalArgumentException("YAML input is null");

		return new Parser(input).parse();
	}

	/** Character offsets in the original document, with an exclusive end. */
	public int startOffset()
	{
		return startOffset;
	}

	public int endOffset()
	{
		return endOffset;
	}

	private Yaml span(int start, int end)
	{
		startOffset = start;
		endOffset = end;

		return this;
	}

	public int type()
	{
		return type;
	}

	public int size()
	{
		if(type != MAPPING && type != SEQUENCE)
			throw new IllegalArgumentException("Expected a YAML mapping or sequence");

		return size;
	}

	/** Returns the mapping key, or null for the root or a sequence element. */
	public String key()
	{
		return key;
	}

	@Override
	public Iterator<Yaml> iterator()
	{
		size();

		return new Cursor(first);
	}

	private static class Cursor implements Iterator<Yaml>
	{
		private Yaml child;

		private Cursor(Yaml first)
		{
			child = first;
		}

		@Override
		public boolean hasNext()
		{
			return child != null;
		}

		@Override
		public Yaml next()
		{
			if(child == null)
				throw new NoSuchElementException("End of YAML container");

			Yaml result = child;
			child = child.next;
			return result;
		}

		@Override
		public void remove()
		{
			throw new UnsupportedOperationException("Cannot remove a YAML value");
		}
	}

	public Yaml get(String key)
	{
		if(type != MAPPING)
			throw new IllegalArgumentException("Expected a YAML mapping");

		for(Yaml child = first; child != null; child = child.next)
			if(child.key.equals(key))
				return child;

		return null;
	}

	public Yaml get(int index)
	{
		if(index < 0 || index >= size())
			throw new IndexOutOfBoundsException("YAML index out of range");

		Yaml child = first;
		for(int i = 0; i < index; i++)
			child = child.next;

		return child;
	}

	public String keyAt(int index)
	{
		if(type != MAPPING)
			throw new IllegalArgumentException("Expected a YAML mapping");

		return get(index).key;
	}

	public String stringValue()
	{
		if(type != STRING)
			throw new IllegalArgumentException("Expected a YAML string");

		return value;
	}

	public boolean booleanValue()
	{
		if(type != BOOLEAN)
			throw new IllegalArgumentException("Expected a YAML boolean");

		return value.equals("true") || value.equals("True") || value.equals("TRUE");
	}

	private void add(String key, Yaml child)
	{
		child.key = key;

		if(last == null)
			first = child;
		else
			last.next = child;

		last = child;
		size++;
	}

	private static class Parser
	{
		private final String input;
		private int index;
		private int start;
		private int end;
		private int indent;
		private int line = 1;

		private Parser(String input)
		{
			this.input = input;
		}

		private Yaml parse()
		{
			if(input.length() > 0 && input.charAt(0) == 0xFEFF)
				index++;

			readLine();
			if(indent < 0)
				return new Yaml(NULL, null);

			Yaml result = readBlock(0);
			if(indent >= 0)
				throw error("Unexpected content or indentation");

			return result;
		}

		private void readLine()
		{
			while(index < input.length())
			{
				start = index;
				end = start;
				while(end < input.length())
				{
					char c = input.charAt(end);
					if(c == '\n' || c == '\r')
						break;

					if((c < 32 && c != '\t') || (c >= 127 && c < 160 && c != 0x85) || c == 0xFFFE || c == 0xFFFF)
						throw error("Invalid character");

					end++;
				}

				//document markers begin at column zero and can have content on the same line
				if(end - start >= 3 && (end - start == 3 || white(input.charAt(start + 3))))
				{
					char c = input.charAt(start);
					if((c == '-' || c == '.') && input.charAt(start + 1) == c && input.charAt(start + 2) == c)
						throw error("Document markers are not supported");
				}

				while(peek() == ' ')
					index++;

				indent = index - start;
				space();

				if(index < end && peek() != '#')
				{
					if(index - start != indent)
						throw error("Tab in indentation");

					return;
				}

				lineBreak();
			}

			indent = -1;
		}

		private void lineBreak()
		{
			index = end;
			if(index < input.length())
			{
				if(input.charAt(index++) == '\r' && index < input.length() && input.charAt(index) == '\n')
					index++;

				line++;
			}
		}

		private void finishLine()
		{
			space();
			if(index < end && !(peek() == '#' && index > start && white(input.charAt(index - 1))))
				throw error("Unexpected content after value");

			lineBreak();
			readLine();
		}

		private Yaml readBlock(int depth)
		{
			checkDepth(depth);

			int begin = index, column = index - start;

			if(isItem())
			{
				Yaml sequence = new Yaml(SEQUENCE, null);
				do
				{
					index++;
					sequence.add(null, readEntry(column, true, depth + 1));
				}
				while(indent == column && isItem());

				return sequence.span(begin, sequence.last.endOffset);
			}

			Yaml key = readValue(false, depth);
			space();
			if(!isColon(false))
			{
				finishLine();
				return key;
			}

			Yaml mapping = new Yaml(MAPPING, null);
			while(true)
			{
				String name = readKey(mapping, key, false);
				mapping.add(name, readEntry(column, false, depth + 1));

				if(indent != column || isItem())
					return mapping.span(begin, mapping.last.endOffset);

				key = readValue(false, depth);
				space();
			}
		}

		private Yaml readEntry(int column, boolean sequence, int depth)
		{
			int begin = index;
			space();
			if(index == end || peek() == '#')
			{
				finishLine();

				//a sequence can start at the same indentation as its mapping key
				if(indent > column || (!sequence && indent == column && isItem()))
					return readBlock(depth);

				return new Yaml(NULL, null).span(begin, begin);
			}

			if(sequence)
				return readBlock(depth);

			Yaml value = readValue(false, depth);
			finishLine();

			return value;
		}

		private boolean isItem()
		{
			return peek() == '-' && (index + 1 == end || white(input.charAt(index + 1)));
		}

		private boolean isColon(boolean flow)
		{
			if(peek() != ':')
				return false;

			if(index + 1 == end)
				return true;

			char c = input.charAt(index + 1);
			return white(c) || (flow && flowIndicator(c));
		}

		private String readKey(Yaml mapping, Yaml key, boolean flow)
		{
			if(key.value == null || peek() != ':' || (!flow && !isColon(false)))
				throw error("Expected a mapping key followed by ':'");

			if(mapping.get(key.value) != null)
				throw error("Duplicate key '" + key.value + '\'');

			index++;
			return key.value;
		}

		private Yaml readValue(boolean flow, int depth)
		{
			int begin = index;
			Yaml value = readToken(flow, depth);

			int last = index;
			while(last > begin && white(input.charAt(last - 1)))
				last--;

			return value.span(begin, last);
		}

		private Yaml readToken(boolean flow, int depth)
		{
			checkDepth(depth);
			char c = peek();

			if(c == '{' || c == '[')
				return readFlow(c == '{', depth);

			if(c == '\'')
				return new Yaml(STRING, readSingleQuoted());
			if(c == '"')
				return new Yaml(STRING, readDoubleQuoted());

			if(index == end || "#&*!|>%@`{},]".indexOf(c) >= 0 || isColon(flow) ||
					((c == '?' || c == '-') && (index + 1 == end || white(input.charAt(index + 1)))))
				throw error("Expected a plain or quoted scalar");

			int begin = index;
			int last = begin;
			while(index < end)
			{
				c = peek();
				if(isColon(flow) || (flow && flowIndicator(c)) ||
						(c == '#' && index > begin && white(input.charAt(index - 1))))
					break;

				index++;
				if(!white(c))
					last = index;
			}

			String value = input.substring(begin, last);
			if(value.equals("true") || value.equals("True") || value.equals("TRUE") ||
					value.equals("false") || value.equals("False") || value.equals("FALSE"))
				return new Yaml(BOOLEAN, value);

			if(value.equals("null") || value.equals("Null") || value.equals("NULL") || value.equals("~"))
				return new Yaml(NULL, value);

			return new Yaml(STRING, value);
		}

		private Yaml readFlow(boolean mapping, int depth)
		{
			Yaml result = new Yaml(mapping ? MAPPING : SEQUENCE, null);
			char close = mapping ? '}' : ']';
			index++;
			space();

			while(peek() != close)
			{
				Yaml value = readValue(true, depth + 1);
				String key = null;
				space();

				if(mapping)
				{
					key = readKey(result, value, true);
					space();
					if(peek() == ',' || peek() == close)
						value = new Yaml(NULL, null).span(index, index);
					else
						value = readValue(true, depth + 1);
					space();
				}

				result.add(key, value);
				if(peek() == close)
					break;

				if(peek() != ',')
					throw error("Expected a comma or the end of the collection");

				index++;
				space();
			}

			index++;
			return result;
		}

		private String readSingleQuoted()
		{
			StringBuilder value = new StringBuilder();
			index++;

			while(index < end)
			{
				char c = input.charAt(index++);
				if(c == '\'')
				{
					if(index == end || input.charAt(index) != '\'')
						return value.toString();

					//two single quotes represent one quote
					index++;
				}

				value.append(c);
			}

			throw error("Unterminated single-quoted value");
		}

		private String readDoubleQuoted()
		{
			StringBuilder value = new StringBuilder();
			index++;

			while(index < end)
			{
				char c = input.charAt(index++);
				if(c == '"')
					return value.toString();

				if(c == '\\')
				{
					if(index == end)
						break;

					c = input.charAt(index++);
					switch(c)
					{
						case '"': case '\\': case '/': case ' ': break;
						case '0': c = 0; break;
						case 'a': c = 7; break;
						case 'b': c = 8; break;
						case 't': case '\t': c = '\t'; break;
						case 'n': c = '\n'; break;
						case 'v': c = 11; break;
						case 'f': c = 12; break;
						case 'r': c = '\r'; break;
						case 'e': c = 27; break;
						case 'N': c = 0x85; break;
						case '_': c = 0xA0; break;
						case 'L': c = 0x2028; break;
						case 'P': c = 0x2029; break;
						case 'x': c = (char) readHex(2); break;
						case 'u': c = (char) readHex(4); break;
						case 'U':
							int code = readHex(8);
							if(code < 0 || code > 0x10FFFF || (code >= 0xD800 && code <= 0xDFFF))
								throw error("Invalid Unicode escape");

							if(code > 0xFFFF)
							{
								code -= 0x10000;
								value.append((char) (0xD800 + (code >> 10)));
								code = 0xDC00 + (code & 1023);
							}

							c = (char) code;
							break;
						default: throw error("Unknown quoted escape");
					}
				}

				value.append(c);
			}

			throw error("Unterminated double-quoted value");
		}

		private int readHex(int digits)
		{
			int value = 0;
			for(int i = 0; i < digits; i++)
			{
				char c = peek();
				if(c >= '0' && c <= '9')
					value = value * 16 + c - '0';
				else if(c >= 'A' && c <= 'F')
					value = value * 16 + c - 'A' + 10;
				else if(c >= 'a' && c <= 'f')
					value = value * 16 + c - 'a' + 10;
				else
					throw error("Expected a hexadecimal digit");

				index++;
			}

			return value;
		}

		private static boolean flowIndicator(char c)
		{
			return c == ',' || c == '[' || c == ']' || c == '{' || c == '}';
		}

		private static boolean white(char c)
		{
			return c == ' ' || c == '\t';
		}

		private void space()
		{
			while(white(peek()))
				index++;
		}

		private char peek()
		{
			return index < end ? input.charAt(index) : (char) 0;
		}

		private void checkDepth(int depth)
		{
			if(depth > 64)
				throw error("YAML nesting exceeds 64 levels");
		}

		private IllegalArgumentException error(String message)
		{
			return new IllegalArgumentException(message + " on line " + line);
		}
	}
}

package java.awt;

/**
 * Look and feel properties inherited by components at paint time.
 * @author Konloch
 * @date 12/18/2026
 */
public final class Theme
{
	private static int revision;
	private final Theme parent;
	private final String component;
	private Property[] values;

	private static class Property
	{
		String name, text;
		Color color;
		int number;
		Property next;
	}

	public Theme()
	{
		this(null, null);
	}

	Theme(Theme parent, String component)
	{
		this.parent = parent;
		this.component = component;
	}

	public static int getRevision()
	{
		return revision;
	}

	// Hash the property suffix so scoped keys need no concatenation during painting.
	private static int bucket(String key)
	{
		int hash = 0;
		for (int i = key.length() - 1; i >= 0 && key.charAt(i) != '.'; i--)
			hash = hash * 31 + key.charAt(i);

		return hash & 31;
	}

	private static String superclass(String scope)
	{
		if (scope.equals("Component"))
			return null;

		if (scope.equals("Panel"))
			return "Canvas";

		if (scope.equals("Frame"))
			return "Window";

		if (scope.equals("TextField") || scope.equals("TextArea"))
			return "TextComponent";

		if (scope.equals("Choice") || scope.equals("List"))
			return "ItemControl";

		if (scope.equals("Canvas") || scope.equals("Window") || scope.equals("Widget"))
			return "Component";

		return "Widget";
	}

	private static int priority(String name, String key, String scope)
	{
		if (name.equals(key))
			return 1;

		if (scope == null || !name.endsWith(key))
			return 0;

		int end = name.length() - key.length() - 1;
		if (end < 1 || name.charAt(end) != '.')
			return 0;

		int offset = name.startsWith("java.awt.") ? 9 : 0;
		int rank = 10;
		for (String type = scope; type != null; type = superclass(type))
		{
			if (end == offset + type.length() && name.startsWith(type, offset))
				return offset == 0 ? rank - 1 : rank;

			rank -= 2;
		}

		return 0;
	}

	private Property find(String key, String scope)
	{
		if (values == null)
			return null;

		Property match = null;
		int best = 0;
		for (Property entry = values[bucket(key)]; entry != null; entry = entry.next)
		{
			int rank = priority(entry.name, key, scope);
			if (rank > best)
			{
				match = entry;
				best = rank;
			}
		}

		return match;
	}

	private Property lookup(String key)
	{
		Property entry = find(key, component);
		if (entry == null && parent != null)
			entry = parent.find(key, component);

		return entry;
	}

	private Property update(String key)
	{
		Property entry = find(key, null);
		if (entry == null)
		{
			if (values == null)
				values = new Property[32];

			int index = bucket(key);
			entry = new Property();
			entry.name = key;
			entry.next = values[index];
			values[index] = entry;
		}

		entry.text = null;
		entry.color = null;
		entry.number = 0;
		revision++;
		return entry;
	}

	public void remove(String key)
	{
		if (values == null)
			return;

		int index = bucket(key);
		Property previous = null;
		for (Property entry = values[index]; entry != null; entry = entry.next)
		{
			if (entry.name.equals(key))
			{
				if (previous == null)
					values[index] = entry.next;
				else
					previous.next = entry.next;

				revision++;
				return;
			}

			previous = entry;
		}
	}

	public Theme getProperties()
	{
		return this;
	}

	public String getProperty(String key)
	{
		Property entry = lookup(key);
		if (entry == null)
			return null;

		if (entry.text == null)
			entry.text = format(entry);

		return entry.text;
	}

	private static String format(Property entry)
	{
		if (entry.color != null)
		{
			char[] rgb = new char[7];
			rgb[0] = '#';
			int value = entry.color.getRGB();
			for (int i = 6; i > 0; i--)
			{
				rgb[i] = "0123456789ABCDEF".charAt(value & 15);
				value >>>= 4;
			}

			return new String(rgb, 0, 7);
		}

		// Work in the negative range so MIN_VALUE needs no special case.
		char[] digits = new char[11];
		int value = entry.number > 0 ? -entry.number : entry.number;
		int pos = digits.length;
		do
		{
			digits[--pos] = (char) ('0' - value % 10);
			value /= 10;
		}
		while (value != 0);

		if (entry.number < 0)
			digits[--pos] = '-';

		return new String(digits, pos, digits.length - pos);
	}

	// Decode #RRGGBB and decimal metrics once, never in the paint loop.
	public String setProperty(String key, String value)
	{
		String previous = getProperty(key);
		if (value == null)
		{
			remove(key);
			return previous;
		}

		Property entry = update(key);
		entry.text = value;

		boolean color = value.startsWith("#");
		boolean negative = value.startsWith("-");
		int start = color || negative ? 1 : 0;
		if (value.length() == start || color && value.length() != 7)
			return previous;

		int radix = color ? 16 : 10;
		int limit = negative ? Integer.MIN_VALUE : -Integer.MAX_VALUE;
		int number = 0;
		for (int i = start; i < value.length(); i++)
		{
			char c = value.charAt(i);
			int digit = c >= '0' && c <= '9' ? c - '0' : c >= 'A' && c <= 'F' ? c - 'A' + 10 :
					c >= 'a' && c <= 'f' ? c - 'a' + 10 : -1;

			if (digit < 0 || digit >= radix || number < limit / radix)
				return previous;

			number *= radix;
			if (number < limit + digit)
				return previous;

			number -= digit;
		}

		if (color)
			entry.color = new Color(-number);
		else
			entry.number = negative ? number : -number;

		return previous;
	}

	public void setInt(String key, int value)
	{
		update(key).number = value;
	}

	public int getInt(String key)
	{
		Property entry = lookup(key);
		if (entry != null)
			return entry.number;

		if (key.equals("padding"))
			return 6;

		if (key.equals("shadowOffset"))
			return 4;

		return key.equals("focusOffset") ? 2 : 0;
	}

	public void setColor(String key, Color value)
	{
		if (value == null)
			remove(key);
		else
			update(key).color = value;
	}

	public Color getColor(String key)
	{
		Property entry = lookup(key);
		if (entry != null && entry.color != null)
			return entry.color;

		if (key.equals("background") || key.equals("pressedForeground") || key.equals("titleForeground"))
			return Color.WHITE;

		if (key.equals("highlight") || key.equals("selectionBackground") || key.equals("inactiveBackground"))
			return Color.LIGHT_GRAY;

		if (key.equals("track") || key.equals("shadow"))
			return Color.GRAY;

		if (key.equals("thumb") || key.equals("titleBackground") || key.equals("pressedBackground"))
			return Color.DARK_GRAY;

		return Color.BLACK;
	}

	public Color getBackground()
	{
		return getColor("background");
	}

	public void setBackground(Color color)
	{
		setColor("background", color);
	}

	public Color getForeground()
	{
		return getColor("foreground");
	}

	public void setForeground(Color color)
	{
		setColor("foreground", color);
	}

	public Color getHighlight()
	{
		return getColor("highlight");
	}

	public void setHighlight(Color color)
	{
		setColor("highlight", color);
	}
}

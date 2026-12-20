package java.awt;

import java.awt.event.KeyEvent;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ScreenKeyboard
{
	private static final String KEYS = "1234567890qwertyuiopasdfghjkl'zxcvbnm.-_";
	private static final String[] ACTIONS = {"Caps", "Space", "Bksp", "Close", "Done"};
	private final TextComponent field;
	private final int left, top, width, height;
	private int column, row = 2;
	private boolean caps;
	boolean submit;

	ScreenKeyboard(TextComponent field, int width, int height)
	{
		this.field = field;
		this.width = Math.max(1, (width - 10) / 10);
		this.height = Math.max(1, (height - 8) / 8);
		left = (width - this.width * 10) / 2;
		top = height - this.height * 5 - 6;
	}

	private char character(int index)
	{
		char c = KEYS.charAt(index);
		return caps && c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c;
	}

	private boolean choose()
	{
		if (row < 4)
			field.handleTyped(character(row * 10 + column));
		else if (column < 2)
			caps = !caps;
		else if (column < 4)
			field.handleTyped(' ');
		else if (column < 6)
			field.backspace();
		else if (column < 8 && field instanceof TextArea)
			field.newline();
		else
		{
			submit = column >= 8 && field instanceof TextField;
			return true;
		}

		return false;
	}

	boolean key(int code)
	{
		if (code == KeyEvent.VK_ESCAPE)
			return true;

		if (code == KeyEvent.VK_ENTER)
		{
			if (field instanceof TextArea)
			{
				field.newline();
				return false;
			}

			submit = true;
			return true;
		}

		if (code == KeyEvent.VK_SPACE)
			return choose();

		if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT)
		{
			int step = row == 4 ? 2 : 1;
			column = (column + 10 + (code == KeyEvent.VK_LEFT ? -step : step)) % 10;
		}
		else if (code == KeyEvent.VK_UP || code == KeyEvent.VK_DOWN)
			row = (row + (code == KeyEvent.VK_UP ? 4 : 1)) % 5;
		else if (code == KeyEvent.VK_BACK_SPACE)
			field.backspace();

		return false;
	}

	boolean above(int y)
	{
		return y < (field.y + field.h > top - 3 ? top - 17 : top - 3);
	}

	boolean click(int x, int y)
	{
		if (x < left || y < top || x >= left + width * 10 || y >= top + height * 5)
			return true;

		column = (x - left) / width;
		row = (y - top) / height;
		return choose();
	}

	private void preview(Graphics g, Theme theme)
	{
		int inset = Math.max(2, theme.getInt("padding"));
		int capacity = (width * 10 - 2 * inset) / 6;
		if (capacity < 1 || top < 18)
			return;

		int caret = field.getCaretPosition();
		int first = caret;
		while (first > 0 && caret - first < capacity && field.characterAt(first - 1) != '\n')
			first--;

		int endOfView = Math.max(first + capacity, caret + capacity / 2);
		int limit = caret;
		while (limit < field.getTextLength() && limit < endOfView && field.characterAt(limit) != '\n')
			limit++;

		first = Math.max(first, limit - capacity);
		int x = left + inset, y = top - 13;
		field.box(g, theme.getBackground(), left - 3, top - 17, width * 10 + 5, 15);

		int start = Math.max(first, field.getSelectionStart());
		int end = Math.min(limit, field.getSelectionEnd());
		if (start < end)
			field.fill(g, theme.getColor("selectionBackground"), x + (start - first) * 6, y - 1, (end - start) * 6, 9);

		char echo = field instanceof TextField ? ((TextField) field).getEchoChar() : (char) 0;
		Color foreground = theme.getForeground(), selected = theme.getColor("selectionForeground");
		for (int i = first; i < limit; i++)
		{
			g.setColor(i >= start && i < end ? selected : foreground);
			BitmapFont.drawChar(g, echo == 0 ? field.characterAt(i) : echo, x + (i - first) * 6, y, 1);
		}

		field.fill(g, theme.getColor("caret"), x + (caret - first) * 6 - 1, y - 1, 1, 9);
	}

	void paint(Graphics g)
	{
		Theme theme = field.getTheme();
		Color background = theme.getBackground(), foreground = theme.getForeground();
		Color highlight = theme.getHighlight(), inactive = theme.getColor("inactiveBackground");
		Color border = theme.getColor("border");

		if (field.y + field.h > top - 3)
			preview(g, theme);

		field.fill(g, border, left - 3, top - 3, width * 10 + 5, height * 5 + 5);

		for (int r = 0; r < 5; r++)
		{
			int step = r == 4 ? 2 : 1;
			int y = top + r * height;
			int baseline = y + (height - 7) / 2;
			for (int c = 0; c < 10; c += step)
			{
				int x = left + c * width;
				int size = step * width;
				boolean selected = row == r && column >= c && column < c + step;
				Color color = r == 4 ? inactive : background;
				field.fill(g, selected ? highlight : color, x, y, size - 1, height - 1);

				if (r == 4)
				{
					String label = c == 0 && caps ? "CAPS" : ACTIONS[c / 2];

					if (c == 6 && field instanceof TextArea)
						label = "Enter";

					field.text(g, foreground, label, x + (size - 6 * label.length()) / 2, baseline);
				}
				else
				{
					g.setColor(foreground);
					BitmapFont.drawChar(g, character(r * 10 + c), x + (size - 6) / 2, baseline, 1);
				}
			}
		}
	}
}

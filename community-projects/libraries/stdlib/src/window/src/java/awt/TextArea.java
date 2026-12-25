package java.awt;

import java.awt.event.KeyEvent;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class TextArea extends TextComponent
{
	public static final int SCROLLBARS_BOTH = 0, SCROLLBARS_VERTICAL_ONLY = 1;
	public static final int SCROLLBARS_HORIZONTAL_ONLY = 2, SCROLLBARS_NONE = 3;
	private static final int CELL = 6, LINE = 9, BAR = 8;
	private final int scrollbars;
	private final boolean vertical, horizontal;
	private int rows, columns;
	private int[] starts = new int[16];
	private int count, longest, first, left, visibleRows, capacity;
	private int preferred = -1, current, affinity = -1;
	private boolean reveal = true, selecting;
	private int dragging, grab;

	public TextArea()
	{
		this("", 0, 0);
	}

	public TextArea(String text)
	{
		this(text, 0, 0);
	}

	public TextArea(int rows, int columns)
	{
		this("", rows, columns);
	}

	public TextArea(String text, int rows, int columns)
	{
		this(text, rows, columns, SCROLLBARS_BOTH);
	}

	public TextArea(String text, int rows, int columns, int scrollbars)
	{
		this.rows = Math.max(0, rows);
		this.columns = Math.max(0, columns);
		this.scrollbars = scrollbars < 0 || scrollbars > SCROLLBARS_NONE ? SCROLLBARS_BOTH : scrollbars;
		vertical = this.scrollbars == SCROLLBARS_BOTH || this.scrollbars == SCROLLBARS_VERTICAL_ONLY;
		horizontal = this.scrollbars == SCROLLBARS_BOTH || this.scrollbars == SCROLLBARS_HORIZONTAL_ONLY;
		setText(text);
		setCaretPosition(0);
	}

	@Override
	protected String themeName()
	{
		return "TextArea";
	}

	public int getScrollbarVisibility()
	{
		return scrollbars;
	}

	public int getRows()
	{
		return rows;
	}

	public void setRows(int rows)
	{
		this.rows = Math.max(0, rows);
		changed();
	}

	public int getColumns()
	{
		return columns;
	}

	public void setColumns(int columns)
	{
		this.columns = Math.max(0, columns);
		changed();
	}

	private int padding()
	{
		return Math.max(2, getTheme().getInt("padding"));
	}

	public Dimension getPreferredSize(int rows, int columns)
	{
		int inset = padding() * 2;
		return new Dimension(Math.max(1, columns) * CELL + inset + (vertical ? BAR : 0),
				Math.max(1, rows) * LINE + inset + (horizontal ? BAR : 0));
	}

	@Override
	public Dimension getPreferredSize()
	{
		return isPreferredSizeSet() ? super.getPreferredSize() : getPreferredSize(rows, columns);
	}

	private static String normalize(String text)
	{
		if (text == null || text.indexOf('\r') < 0)
			return text;

		char[] copy = new char[text.length()];
		int length = 0;
		for (int i = 0; i < text.length(); i++)
		{
			char c = text.charAt(i);
			if (c == '\r')
			{
				c = '\n';
				if (i + 1 < text.length() && text.charAt(i + 1) == '\n')
					i++;
			}

			copy[length++] = c;
		}

		return new String(copy, 0, length);
	}

	@Override
	public void setText(String text)
	{
		super.setText(normalize(text));
	}

	public void append(String text)
	{
		insert(text, getTextLength());
	}

	public void insert(String text, int position)
	{
		replaceRange(text, position, position);
	}

	public void replaceRange(String text, int start, int end)
	{
		replaceRangeImpl(normalize(text), start, end);
	}

	@Override
	void caretChanged(boolean textChanged)
	{
		if (textChanged)
			count = 0;

		preferred = affinity = -1;
		reveal = true;
	}

	private void addLine(int start)
	{
		if (count == starts.length)
		{
			int[] larger = new int[count * 2];
			for (int i = 0; i < count; i++)
				larger[i] = starts[i];

			starts = larger;
		}

		starts[count++] = start;
	}

	private int end(int row)
	{
		if (row + 1 == count)
			return getTextLength();

		int next = starts[row + 1];
		return characterAt(next - 1) == '\n' ? next - 1 : next;
	}

	private void layoutLines()
	{
		count = longest = 0;
		addLine(0);

		// Wrap without inserting newlines into the editable buffer.
		boolean surrogates = hasHighSurrogates();
		int length = getTextLength();
		int widthUsed = 0;
		for (int i = 0; i < length; i = surrogates ? next(i) : i + 1)
		{
			if (characterAt(i) == '\n')
			{
				longest = Math.max(longest, widthUsed);
				widthUsed = 0;
				addLine(i + 1);
				continue;
			}

			if (!horizontal && widthUsed == capacity)
			{
				widthUsed = 0;
				addLine(i);
			}

			widthUsed++;
		}

		longest = Math.max(longest, widthUsed);
	}

	private void layout()
	{
		int inset = padding() * 2;
		int width = Math.max(1, (w - inset - (vertical ? BAR : 0)) / CELL);
		int height = Math.max(1, (h - inset - (horizontal ? BAR : 0)) / LINE);
		if (!reveal && capacity == width && visibleRows == height)
			return;

		boolean wrap = !horizontal && capacity != width;
		capacity = width;
		visibleRows = height;
		reveal = false;

		if (count == 0 || wrap)
			layoutLines();

		int caret = getCaretPosition();
		current = 0;
		int limit = count;
		while (current + 1 < limit)
		{
			int middle = (current + limit) >>> 1;

			if (starts[middle] <= caret)
				current = middle;
			else
				limit = middle;
		}

		// At a soft break the same offset may also be the end of the previous row.
		if (current > 0 && affinity == current - 1 && caret == end(affinity))
			current--;

		int column = cells(starts[current], caret);
		first = Math.max(0, Math.min(first, count - visibleRows));
		first = Math.max(current - visibleRows + 1, Math.min(first, current));
		left = Math.max(0, Math.min(left, longest - capacity));
		left = Math.max(column - capacity, Math.min(left, column));
	}

	private void move(int row, int column, boolean extend)
	{
		moveCaret(advance(starts[row], end(row), column), extend);
		affinity = row;
	}

	@Override
	boolean handleKey(KeyEvent event)
	{
		int code = event.getKeyCode();
		boolean extend = event.isShiftDown();
		if (code == KeyEvent.VK_ENTER)
		{
			newline();
			return true;
		}

		if (code == KeyEvent.VK_HOME || code == KeyEvent.VK_END)
		{
			if (event.isControlDown() || event.isMetaDown())
				return super.handleKey(event);

			layout();
			moveCaret(code == KeyEvent.VK_HOME ? starts[current] : end(current), extend);
			affinity = current;
			return true;
		}

		if (code != KeyEvent.VK_UP && code != KeyEvent.VK_DOWN && code != KeyEvent.VK_PAGE_UP && code != KeyEvent.VK_PAGE_DOWN)
			return super.handleKey(event);

		layout();
		int column = preferred < 0 ? cells(starts[current], getCaretPosition()) : preferred;
		int step = code == KeyEvent.VK_UP || code == KeyEvent.VK_DOWN ? 1 : visibleRows;
		int row = current + (code == KeyEvent.VK_UP || code == KeyEvent.VK_PAGE_UP ? -step : step);
		move(Math.max(0, Math.min(count - 1, row)), column, extend);
		preferred = column;
		return true;
	}

	boolean editing()
	{
		return dragging == 0 && !selecting;
	}

	@Override
	boolean scroll(int lines)
	{
		layout();
		int next = Math.max(0, Math.min(count - visibleRows, first + lines));
		if (first == next)
			return false;

		first = next;
		changed();
		return true;
	}

	private int span(boolean down)
	{
		return down ? h - 2 - (horizontal ? BAR : 0) : w - 2 - (vertical ? BAR : 0);
	}

	private int range(boolean down)
	{
		return down ? count - visibleRows : longest - capacity;
	}

	private int thumb(boolean down)
	{
		int size = span(down);
		if (range(down) <= 0)
			return size;

		int extent = down ? visibleRows : capacity;
		return Math.min(size, Math.max(5, size * extent / (extent + range(down))));
	}

	private int offset(boolean down)
	{
		if (range(down) <= 0)
			return 0;

		return (span(down) - thumb(down)) * (down ? first : left) / range(down);
	}

	@Override
	void press(int px, int py)
	{
		layout();
		selecting = false;
		dragging = vertical && px >= x + w - BAR ? 1 : horizontal && py >= y + h - BAR ? 2 : 0;
		if (dragging != 0)
		{
			boolean down = dragging == 1;
			grab = (down ? py - y : px - x) - 1 - offset(down);
			if (grab >= 0 && grab < thumb(down))
				return;

			grab = thumb(down) / 2;
			drag(px, py);
			return;
		}

		position(px, py, false);
	}

	@Override
	void drag(int px, int py)
	{
		layout();
		if (dragging == 0)
		{
			position(px, py, true);
			selecting = getSelectionStart() != getSelectionEnd();
			return;
		}

		boolean down = dragging == 1;
		int travel = span(down) - thumb(down);
		if (travel <= 0)
			return;

		int pixel = (down ? py - y : px - x) - 1 - grab;
		int value = (Math.max(0, Math.min(travel, pixel)) * range(down) + travel / 2) / travel;
		if (down)
			first = value;
		else
			left = value;

		changed();
	}

	private void position(int px, int py, boolean extend)
	{
		int inset = padding();
		int row = first + (py - y - inset) / LINE;
		int column = left + (px - x - inset + CELL / 2) / CELL;
		move(Math.max(0, Math.min(count - 1, row)), Math.max(0, column), extend);
	}

	private void paintBar(Graphics g, Theme theme, boolean down)
	{
		int px = down ? x + w - BAR : x + 1;
		int py = down ? y + 1 : y + h - BAR;
		int size = span(down), position = offset(down), length = thumb(down);
		fill(g, theme.getColor("track"), px, py, down ? BAR - 1 : size, down ? size : BAR - 1);
		fill(g, theme.getColor("thumb"), down ? px + 1 : px + position, down ? py + position : py + 1,
				down ? BAR - 3 : length, down ? length : BAR - 3);
	}

	@Override
	public void paint(Graphics g)
	{
		Theme theme = getTheme();
		box(g, theme.getBackground(), x, y, w, h);

		int inset = padding();
		if (w < inset * 2 + CELL + (vertical ? BAR : 0) || h < inset * 2 + LINE + (horizontal ? BAR : 0))
			return;

		layout();
		if (vertical)
			paintBar(g, theme, true);

		if (horizontal)
			paintBar(g, theme, false);

		int selection = getSelectionStart(), stop = getSelectionEnd();
		Color foreground = theme.getForeground(), selected = theme.getColor("selectionForeground");
		Color highlight = theme.getColor("selectionBackground");
		int limit = Math.min(count, first + visibleRows);
		for (int row = first; row < limit; row++)
		{
			int top = y + inset + (row - first) * LINE;
			int last = end(row);
			int start = advance(starts[row], last, left);

			if (start == last && cells(starts[row], last) < left)
				continue;

			int until = advance(start, last, capacity);
			int from = Math.max(selection, start);
			int limitOffset = row + 1 < count ? starts[row + 1] : last;
			int to = Math.min(stop, advance(start, limitOffset, capacity));

			if (from < to)
				fill(g, highlight, x + inset + cells(start, from) * CELL, top, cells(from, to) * CELL, LINE);

			int px = x + inset;
			for (int i = start; i < until; i = next(i))
			{
				g.setColor(i >= from && i < to ? selected : foreground);
				BitmapFont.drawChar(g, codePointAt(i), px, top + 1, 1);
				px += CELL;
			}

			int caret = getCaretPosition();

			if (row == current && caret >= start && caret <= until && hasFocus() && isEditable())
				fill(g, theme.getColor("caret"), x + inset + cells(start, caret) * CELL - 1, top, 1, LINE);
		}
	}
}

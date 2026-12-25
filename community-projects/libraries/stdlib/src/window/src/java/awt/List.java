package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class List extends ItemControl
{
	private final int rows;
	private int first, grab;
	private boolean scrolling;

	public List()
	{
		this(4);
	}

	public List(int rows)
	{
		this.rows = rows > 0 ? rows : 4;
	}

	public int getRows()
	{
		return rows;
	}

	@Override
	public void removeAll()
	{
		super.removeAll();
		first = 0;
		scrolling = false;
	}

	@Override
	public void select(int index)
	{
		if (index < 0 || index >= count)
			return;

		super.select(index);

		if (index < first)
			first = index;
		else if (index >= first + rows)
			first = index - rows + 1;
	}

	@Override
	boolean arrow(int delta)
	{
		if (count == 0)
			return false;

		choose(Math.max(0, Math.min(count - 1, selected + delta)));
		return true;
	}

	@Override
	boolean scroll(int steps)
	{
		int next = Math.max(0, Math.min(count - rows, first + steps));
		if (first == next)
			return false;

		first = next;
		changed();
		return true;
	}

	private int thumbHeight()
	{
		return Math.min(h - 4, Math.max(4, (h - 4) * rows / count));
	}

	private int thumbTop()
	{
		return y + 2 + first * (h - 4 - thumbHeight()) / (count - rows);
	}

	@Override
	void press(int px, int py)
	{
		scrolling = count > rows && px >= x + w - 11;

		if (scrolling)
		{
			grab = py - thumbTop();
			if (grab < 0 || grab >= thumbHeight())
				grab = thumbHeight() / 2;
		}

		drag(px, py);
	}

	@Override
	void drag(int px, int py)
	{
		if (scrolling)
		{
			int travel = h - 4 - thumbHeight();
			if (travel <= 0)
				return;

			int position = Math.max(0, Math.min(travel, py - y - 2 - grab));
			first = (position * (count - rows) + travel / 2) / travel;
		}
		else if (h > 4 && py >= y + 2 && py < y + h - 2)
			choose(first + (py - y - 2) * rows / (h - 4));
	}

	@Override
	protected String themeName()
	{
		return "List";
	}

	@Override
	public void paint(Graphics g)
	{
		Theme theme = getTheme();
		Color foreground = theme.getForeground();
		int padding = theme.getInt("padding");

		box(g, theme.getBackground(), x, y, w, h);

		int width = count > rows ? w - 13 : w - 2;
		for (int row = 0; row < rows && first + row < count; row++)
		{
			int top = y + 2 + row * (h - 4) / rows;
			int bottom = y + 2 + (row + 1) * (h - 4) / rows;
			Color color = foreground;

			if (first + row == selected)
			{
				fill(g, theme.getColor("selectionBackground"), x + 1, top, width, bottom - top);
				color = theme.getColor("selectionForeground");
			}

			text(g, color, getItem(first + row), x + padding, top + (bottom - top - 7) / 2);
		}

		if (count > rows)
		{
			box(g, theme.getColor("inactiveBackground"), x + w - 11, y, 11, h);
			fill(g, theme.getColor("track"), x + w - 9, thumbTop(), 7, thumbHeight());
		}
	}
}

package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Choice extends ItemControl
{
	private boolean open;
	private int highlight, first;

	@Override
	public void add(String item)
	{
		super.add(item);

		if (selected < 0)
			select(0);
	}

	@Override
	public void removeAll()
	{
		super.removeAll();
		dismiss();
	}

	@Override
	public boolean contains(int px, int py)
	{
		return super.contains(px, py) || open && px >= x && px < x + w && py >= y - rows() * h && py < y;
	}

	private int rows()
	{
		return h > 0 ? Math.min(count, Math.max(1, y / h)) : 0;
	}

	private void reveal()
	{
		int rows = rows();
		first = Math.max(0, Math.min(first, count - rows));

		if (highlight < first)
			first = highlight;
		else if (highlight >= first + rows)
			first = highlight - rows + 1;
	}

	@Override
	boolean popup()
	{
		return open;
	}

	@Override
	void dismiss()
	{
		open = false;
	}

	@Override
	void activate()
	{
		if (count == 0)
			return;

		if (open)
		{
			dismiss();
			choose(highlight);
		}
		else
		{
			highlight = selected;
			reveal();
			open = true;
		}
	}

	@Override
	boolean arrow(int delta)
	{
		if (count == 0)
			return false;

		if (open)
		{
			highlight = Math.max(0, Math.min(count - 1, highlight + delta));
			reveal();
		}
		else
			choose(Math.max(0, Math.min(count - 1, selected + delta)));

		return true;
	}

	@Override
	boolean scroll(int steps)
	{
		int previous = open ? highlight : selected;
		if (!arrow(steps) || previous == (open ? highlight : selected))
			return false;

		changed();
		return true;
	}

	@Override
	void press(int px, int py)
	{
		drag(px, py);
	}

	@Override
	void drag(int px, int py)
	{
		if (open && py < y && contains(px, py))
			highlight = first + (py - y + rows() * h) / h;
	}

	@Override
	protected String themeName()
	{
		return "Choice";
	}

	@Override
	public void paint(Graphics g)
	{
		Theme theme = getTheme();
		Color foreground = theme.getForeground();
		Color background = theme.getBackground();
		int padding = theme.getInt("padding");

		box(g, pressed ? theme.getColor("inactiveBackground") : background, x, y, w, h);

		if (selected >= 0)
			text(g, foreground, getSelectedItem(), x + padding, y + (h - 7) / 2);

		int middle = y + h / 2;
		for (int i = 0; i < 5; i++)
		{
			int line = open ? middle + 2 - i : middle - 2 + i;
			fill(g, foreground, x + w - 14 + i, line, 1, 1);
			fill(g, foreground, x + w - 6 - i, line, 1, 1);
		}

		if (!open)
			return;

		reveal();
		int rows = rows();
		int top = y - rows * h;
		box(g, background, x, top, w, rows * h + 1);

		for (int i = 0; i < rows; i++)
		{
			int row = top + i * h;
			Color color = foreground;

			if (first + i == highlight)
			{
				fill(g, theme.getColor("selectionBackground"), x + 1, row + 1, w - 2, h - 1);
				color = theme.getColor("selectionForeground");
			}

			text(g, color, getItem(first + i), x + padding, row + (h - 7) / 2);
		}
	}
}

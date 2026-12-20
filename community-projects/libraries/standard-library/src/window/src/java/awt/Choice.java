package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Choice extends ItemControl
{
	private boolean open;
	private int highlight;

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
		return super.contains(px, py) || open && px >= x && px < x + w && py >= y - count * h && py < y;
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
			open = true;
		}
	}

	@Override
	boolean arrow(int delta)
	{
		if (count == 0)
			return false;

		if (open)
			highlight = Math.max(0, Math.min(count - 1, highlight + delta));
		else
			choose(Math.max(0, Math.min(count - 1, selected + delta)));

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
			highlight = (py - y + count * h) / h;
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

		int top = y - count * h;
		box(g, background, x, top, w, count * h + 1);

		for (int i = 0; i < count; i++)
		{
			int row = top + i * h;
			Color color = foreground;

			if (i == highlight)
			{
				fill(g, theme.getColor("selectionBackground"), x + 1, row + 1, w - 2, h - 1);
				color = theme.getColor("selectionForeground");
			}

			text(g, color, getItem(i), x + padding, row + (h - 7) / 2);
		}
	}
}

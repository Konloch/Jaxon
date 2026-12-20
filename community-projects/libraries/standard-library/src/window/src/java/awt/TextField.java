package java.awt;

import java.awt.event.ActionListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class TextField extends TextComponent
{
	private final ActionListeners actions = new ActionListeners(this);
	private int columns, first;
	private char echo;

	public TextField()
	{
		this("", 0);
	}

	public TextField(int columns)
	{
		this("", columns);
	}

	public TextField(String text)
	{
		this(text, text == null ? 0 : text.length());
	}

	public TextField(String text, int columns)
	{
		this.columns = Math.max(0, columns);
		setText(text);
	}

	@Override
	protected String themeName()
	{
		return "TextField";
	}

	@Override
	public void setText(String text)
	{
		if (text != null && (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0))
		{
			char[] line = new char[text.length()];
			for (int i = 0; i < line.length; i++)
			{
				char c = text.charAt(i);
				line[i] = c == '\n' || c == '\r' ? ' ' : c;
			}

			text = new String(line, 0, line.length);
		}

		super.setText(text);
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

	public char getEchoChar()
	{
		return echo;
	}

	public boolean echoCharIsSet()
	{
		return echo != 0;
	}

	public void setEchoChar(char echo)
	{
		this.echo = echo;
		changed();
	}

	public void addActionListener(ActionListener listener)
	{
		actions.add(listener);
	}

	public void removeActionListener(ActionListener listener)
	{
		actions.remove(listener);
	}

	@Override
	void activate()
	{
		actions.fire(getText());
	}

	@Override
	void click()
	{
		// Pointer input sets the caret. Only Enter submits the field.
	}

	private int padding()
	{
		return Math.max(2, getTheme().getInt("padding"));
	}

	public Dimension getPreferredSize(int columns)
	{
		return new Dimension(Math.max(1, columns) * 6 + padding() * 2, 15);
	}

	@Override
	public Dimension getPreferredSize()
	{
		if (isPreferredSizeSet())
			return super.getPreferredSize();

		return getPreferredSize(columns > 0 ? columns : getTextLength());
	}

	private int position(int px)
	{
		if (px < x)
			return first - 1;

		return first + (px - x - padding() + 3) / 6;
	}

	@Override
	void press(int px, int py)
	{
		setCaretPosition(position(px));
	}

	@Override
	void drag(int px, int py)
	{
		moveCaret(position(px), true);
	}

	@Override
	public void paint(Graphics g)
	{
		Theme theme = getTheme();
		box(g, theme.getBackground(), x, y, w, h);

		int inset = padding();
		int capacity = (w - 2 * inset) / 6;
		if (capacity < 1 || h < 11)
			return;

		int caret = getCaretPosition();
		first = Math.max(0, Math.min(first, getTextLength() - capacity));
		if (caret < first)
			first = caret;
		else if (caret > first + capacity)
			first = caret - capacity;

		int left = x + inset, top = y + (h - 7) / 2;
		int limit = Math.min(getTextLength(), first + capacity);
		int start = Math.max(first, getSelectionStart());
		int end = Math.min(limit, getSelectionEnd());
		if (start < end)
			fill(g, theme.getColor("selectionBackground"), left + (start - first) * 6, top - 1, (end - start) * 6, 9);

		Color foreground = theme.getForeground();
		Color selected = theme.getColor("selectionForeground");
		for (int i = first; i < limit; i++)
		{
			g.setColor(i >= start && i < end ? selected : foreground);
			BitmapFont.drawChar(g, echo == 0 ? characterAt(i) : echo, left + (i - first) * 6, top, 1);
		}

		if (hasFocus() && isEditable())
			fill(g, theme.getColor("caret"), left + (caret - first) * 6 - 1, top - 1, 1, 9);
	}
}

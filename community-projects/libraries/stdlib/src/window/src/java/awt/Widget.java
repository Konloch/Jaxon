package java.awt;

import java.awt.event.KeyEvent;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class Widget extends Component
{
	int x, y, w, h;
	boolean pressed;
	Panel owner;

	@Override
	protected String themeName()
	{
		return "Widget";
	}

	public void setBounds(int x, int y, int width, int height)
	{
		setSize(width, height);
		this.x = x;
		this.y = owner == null ? y : y - owner.getScrollPosition();
		w = width;
		h = height;
		changed();
	}

	void changed()
	{
		if (owner != null)
			owner.invalidate();
	}

	boolean focusable()
	{
		return isVisible() && isEnabled() && isFocusable();
	}

	@Override
	void focusabilityChanged()
	{
		if (owner != null)
			owner.availabilityChanged(this);
	}

	@Override
	public boolean requestFocusInWindow()
	{
		if (owner == null || !focusable())
			return false;

		owner.focus(this);
		return hasFocus();
	}

	@Override
	public boolean isShowing()
	{
		return isVisible() && owner != null && owner.isShowing();
	}

	public boolean contains(int x, int y)
	{
		return x >= this.x && y >= this.y && x < this.x + w && y < this.y + h;
	}

	void fill(Graphics g, Color color, int x, int y, int width, int height)
	{
		g.setColor(color);
		g.fillRect(x, y, width, height);
	}

	void box(Graphics g, Color color, int x, int y, int width, int height)
	{
		fill(g, color, x, y, width, height);
		g.setColor(getTheme().getColor("border"));
		g.drawRect(x, y, width - 1, height - 1);
	}

	void text(Graphics g, Color color, String value, int x, int y)
	{
		g.setColor(color);
		g.drawString(value, x, y + 7);
	}

	void click()
	{
		activate();
	}

	boolean handleKey(KeyEvent event)
	{
		return false;
	}

	boolean handleTyped(char value)
	{
		return false;
	}

	void activate()
	{
	}

	boolean arrow(int delta)
	{
		return false;
	}

	void press(int x, int y)
	{
	}

	void drag(int x, int y)
	{
	}

	boolean popup()
	{
		return false;
	}

	void dismiss()
	{
	}
}

package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Label extends Widget
{
	public static final int LEFT = 0, CENTER = 1, RIGHT = 2;
	private String value;
	private int alignment;

	public Label(String text)
	{
		this(text, LEFT);
	}

	public Label(String text, int alignment)
	{
		setFocusable(false);
		setText(text);
		this.alignment = alignment;
	}

	public void setText(String text)
	{
		value = text == null ? "" : text;
		changed();
	}

	public String getText()
	{
		return value;
	}

	@Override
	protected String themeName()
	{
		return "Label";
	}

	@Override
	public void paint(Graphics g)
	{
		int offset = w - value.length() * 6;
		fill(g, getBackground(), x, y, w, h);
		text(g, getForeground(), value, x + (alignment == RIGHT ? offset : alignment == CENTER ? offset / 2 : 0), y + (h - 7) / 2);
	}
}

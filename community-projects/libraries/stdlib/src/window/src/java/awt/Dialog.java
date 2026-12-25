package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Dialog extends Widget
{
	private String title, message, detail;
	final Button cancel, confirm;

	public Dialog(String title, String message, String detail, Button cancel, Button confirm)
	{
		this.title = title;
		this.message = message;
		this.detail = detail;
		this.cancel = cancel;
		this.confirm = confirm;
	}

	public void setMessage(String message)
	{
		this.message = message;
	}

	@Override
	public void setBounds(int x, int y, int width, int height)
	{
		super.setBounds(x, y, width, height);
		int size = (width - 24) / 2;
		cancel.setBounds(x + 8, y + height - 23, size, 15);
		confirm.setBounds(x + width - 8 - size, y + height - 23, size, 15);
	}

	@Override
	protected String themeName()
	{
		return "Dialog";
	}

	@Override
	public void paint(Graphics g)
	{
		Theme theme = getTheme();
		int offset = theme.getInt("shadowOffset");
		Color foreground = theme.getForeground();

		if (offset != 0)
			fill(g, theme.getColor("shadow"), x + offset, y + offset, w, h);

		fill(g, theme.getColor("titleBackground"), x, y, w, h);
		fill(g, theme.getBackground(), x + 3, y + 16, w - 6, h - 19);
		text(g, theme.getColor("titleForeground"), title, x + 8, y + 4);
		text(g, foreground, message, x + 9, y + 24);
		text(g, foreground, detail, x + 9, y + 36);
	}
}

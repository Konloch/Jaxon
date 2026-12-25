package java.awt;

import java.awt.event.ActionListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Button extends Widget
{
	private final ActionListeners actions = new ActionListeners(this);
	private String label, command;
	private String background = "background";

	public Button()
	{
		this("");
	}

	public Button(String label)
	{
		setLabel(label);
	}

	public void setLabel(String label)
	{
		this.label = label == null ? "" : label;
		changed();
	}

	public String getLabel()
	{
		return label;
	}

	public void setHighlighted(boolean highlighted)
	{
		background = highlighted ? "highlight" : "inactiveBackground";
		changed();
	}

	public void setActionCommand(String command)
	{
		this.command = command;
	}

	public String getActionCommand()
	{
		return command == null ? label : command;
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
		actions.fire(getActionCommand());
	}

	@Override
	protected String themeName()
	{
		return "Button";
	}

	@Override
	public void paint(Graphics g)
	{
		Theme theme = getTheme();
		Color foreground = pressed ? theme.getColor("pressedForeground") : theme.getForeground();
		Color color = theme.getColor(pressed ? "pressedBackground" : background);

		box(g, color, x, y, w, h);
		text(g, foreground, label, x + (w - label.length() * 6 + 1) / 2, y + (h - 7) / 2);
	}
}

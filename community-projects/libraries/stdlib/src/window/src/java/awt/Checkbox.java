package java.awt;

import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Checkbox extends Widget implements ItemSelectable
{
	private final Listeners items = new Listeners();
	private final ItemEvent event = new ItemEvent(this);
	private final Object[] selection = new Object[1];
	private final CheckboxGroup group;
	private String label;
	private boolean state;

	public Checkbox(String label, boolean state)
	{
		this(label, state, null);
	}

	public Checkbox(String label, boolean state, CheckboxGroup group)
	{
		this.group = group;
		setLabel(label);
		setState(state);
	}

	public CheckboxGroup getCheckboxGroup()
	{
		return group;
	}

	public String getLabel()
	{
		return label;
	}

	public void setLabel(String label)
	{
		this.label = label == null ? "" : label;
	}

	public boolean getState()
	{
		return group == null ? state : group.getSelectedCheckbox() == this;
	}

	public void setState(boolean state)
	{
		if (group == null)
			this.state = state;
		else if (state)
			group.setSelectedCheckbox(this);
	}

	@Override
	public Object[] getSelectedObjects()
	{
		if (!getState())
			return null;

		selection[0] = label;
		return selection;
	}

	@Override
	public void addItemListener(ItemListener listener)
	{
		if (listener != null)
			items.add(listener);
	}

	@Override
	public void removeItemListener(ItemListener listener)
	{
		items.remove(listener);
	}

	@Override
	void activate()
	{
		if (group != null && getState())
			return;

		setState(!getState());
		event.set(label, getState() ? ItemEvent.SELECTED : ItemEvent.DESELECTED);

		for (int i = 0; i < items.size(); i++)
		{
			ItemListener listener = (ItemListener) items.get(i);
			listener.itemStateChanged(event);
		}
	}

	@Override
	protected String themeName()
	{
		return "Checkbox";
	}

	@Override
	public void paint(Graphics g)
	{
		int top = y + (h - 9) / 2;
		Theme theme = getTheme();
		Color color = pressed ? theme.getHighlight() : theme.getBackground();
		Color foreground = theme.getForeground();

		if (group == null)
		{
			box(g, color, x, top, 10, 10);

			if (state)
			{
				for (int i = 0; i < 3; i++)
					fill(g, foreground, x + 2 + i, top + 4 + i, 1, 2);

				for (int i = 0; i < 3; i++)
					fill(g, foreground, x + 5 + i, top + 5 - i, 1, 2);
			}
		}
		else
		{
			Color border = theme.getColor("border");
			fill(g, border, x + 2, top, 5, 9);
			fill(g, border, x + 1, top + 1, 7, 7);
			fill(g, border, x, top + 2, 9, 5);
			fill(g, color, x + 2, top + 1, 5, 7);
			fill(g, color, x + 1, top + 2, 7, 5);

			if (getState())
				fill(g, foreground, x + 3, top + 3, 3, 3);
		}

		text(g, foreground, label, x + 13, y + (h - 7) / 2);
	}
}

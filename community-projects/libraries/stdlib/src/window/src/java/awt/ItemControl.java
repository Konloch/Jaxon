package java.awt;

import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class ItemControl extends Widget implements ItemSelectable
{
	private final Listeners listeners = new Listeners();
	private final ItemEvent event = new ItemEvent(this);
	private final Object[] selection = new Object[1];
	private String[] items = new String[4];
	int count, selected = -1;

	@Override
	protected String themeName()
	{
		return "ItemControl";
	}

	public void add(String item)
	{
		if (count == items.length)
		{
			String[] larger = new String[count * 2];
			for (int i = 0; i < count; i++)
				larger[i] = items[i];

			items = larger;
		}

		items[count++] = item == null ? "" : item;
	}

	public void removeAll()
	{
		for (int i = 0; i < count; i++)
			items[i] = null;

		count = 0;
		selected = -1;
		selection[0] = null;
	}

	public int getItemCount()
	{
		return count;
	}

	public String getItem(int index)
	{
		return index >= 0 && index < count ? items[index] : null;
	}

	public void select(int index)
	{
		if (index >= 0 && index < count)
			selected = index;
	}

	public int getSelectedIndex()
	{
		return selected;
	}

	public String getSelectedItem()
	{
		return getItem(selected);
	}

	@Override
	public Object[] getSelectedObjects()
	{
		if (selected < 0)
			return null;

		selection[0] = items[selected];
		return selection;
	}

	@Override
	public void addItemListener(ItemListener listener)
	{
		if (listener != null)
			listeners.add(listener);
	}

	@Override
	public void removeItemListener(ItemListener listener)
	{
		listeners.remove(listener);
	}

	void choose(int index)
	{
		if (index < 0 || index >= count || index == selected)
			return;

		select(index);
		event.set(items[index], ItemEvent.SELECTED);

		for (int i = 0; i < listeners.size(); i++)
		{
			ItemListener listener = (ItemListener) listeners.get(i);
			listener.itemStateChanged(event);
		}
	}
}

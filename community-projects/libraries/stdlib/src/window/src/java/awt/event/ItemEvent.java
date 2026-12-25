package java.awt.event;

import java.awt.ItemSelectable;
import java.awt.Widget;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class ItemEvent
{
	public static final int ITEM_STATE_CHANGED = 701;
	public static final int SELECTED = 1, DESELECTED = 2;

	private final ItemSelectable source;
	private Object item;
	private int state, id = ITEM_STATE_CHANGED;

	public ItemEvent(Widget source)
	{
		this.source = (ItemSelectable) source;
	}

	public ItemEvent(ItemSelectable source, int id, Object item, int state)
	{
		this.source = source;
		this.id = id;
		set(item, state);
	}

	public void set(Object item, int state)
	{
		this.item = item;
		this.state = state;
	}

	public Object getSource()
	{
		return source;
	}

	public ItemSelectable getItemSelectable()
	{
		return source;
	}

	public int getID()
	{
		return id;
	}

	public Object getItem()
	{
		return item;
	}

	public int getStateChange()
	{
		return state;
	}
}

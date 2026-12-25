package java.awt.event;

import java.awt.Component;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class ComponentEvent
{
	public static final int COMPONENT_MOVED = 100;
	public static final int COMPONENT_RESIZED = 101;
	public static final int COMPONENT_SHOWN = 102;
	public static final int COMPONENT_HIDDEN = 103;

	private final Component source;
	private int id;

	public ComponentEvent(Component source, int id)
	{
		if (source == null)
			throw new IllegalArgumentException("Event source is null");

		this.source = source;
		this.id = id;
	}

	public Component getComponent()
	{
		return source;
	}

	public Object getSource()
	{
		return source;
	}

	public int getID()
	{
		return id;
	}

	//The dispatcher reuses each component's events between callbacks.
	public void reset(int id)
	{
		this.id = id;
	}
}

package java.awt.event;

import java.awt.Component;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class FocusEvent extends ComponentEvent
{
	public static final int FOCUS_GAINED = 1004;
	public static final int FOCUS_LOST = 1005;

	private final boolean temporary;

	public FocusEvent(Component source, int id)
	{
		this(source, id, false);
	}

	public FocusEvent(Component source, int id, boolean temporary)
	{
		super(source, id);
		this.temporary = temporary;
	}

	public boolean isTemporary()
	{
		return temporary;
	}
}

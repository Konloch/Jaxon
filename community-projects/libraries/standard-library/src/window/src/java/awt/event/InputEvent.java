package java.awt.event;

import java.awt.Component;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public abstract class InputEvent extends ComponentEvent
{
	public static final int SHIFT_MASK = 1;
	public static final int CTRL_MASK = 2;
	public static final int META_MASK = 4;
	public static final int ALT_MASK = 8;
	public static final int BUTTON1_MASK = 16;
	public static final int ALT_GRAPH_MASK = 32;
	public static final int BUTTON2_MASK = ALT_MASK;
	public static final int BUTTON3_MASK = META_MASK;

	public static final int SHIFT_DOWN_MASK = 64;
	public static final int CTRL_DOWN_MASK = 128;
	public static final int META_DOWN_MASK = 256;
	public static final int ALT_DOWN_MASK = 512;
	public static final int BUTTON1_DOWN_MASK = 1024;
	public static final int BUTTON2_DOWN_MASK = 2048;
	public static final int BUTTON3_DOWN_MASK = 4096;
	public static final int ALT_GRAPH_DOWN_MASK = 8192;

	private int modifiers;
	private boolean consumed;

	InputEvent(Component source, int id, int modifiers)
	{
		super(source, id);
		this.modifiers = modifiers;
	}

	void reset(int id, int modifiers)
	{
		super.reset(id);
		this.modifiers = modifiers;
		consumed = false;
	}

	public int getModifiers()
	{
		int mask = modifiers & 63;

		if (isShiftDown())
			mask |= SHIFT_MASK;

		if (isControlDown())
			mask |= CTRL_MASK;

		if (isMetaDown())
			mask |= META_MASK;

		if (isAltDown())
			mask |= ALT_MASK;

		if (isAltGraphDown())
			mask |= ALT_GRAPH_MASK;

		return mask;
	}

	public int getModifiersEx()
	{
		return modifiers;
	}

	public boolean isShiftDown()
	{
		return (modifiers & SHIFT_DOWN_MASK) != 0;
	}

	public boolean isControlDown()
	{
		return (modifiers & CTRL_DOWN_MASK) != 0;
	}

	public boolean isMetaDown()
	{
		return (modifiers & META_DOWN_MASK) != 0;
	}

	public boolean isAltDown()
	{
		return (modifiers & ALT_DOWN_MASK) != 0;
	}

	public boolean isAltGraphDown()
	{
		return (modifiers & ALT_GRAPH_DOWN_MASK) != 0;
	}

	public void consume()
	{
		consumed = true;
	}

	public boolean isConsumed()
	{
		return consumed;
	}
}

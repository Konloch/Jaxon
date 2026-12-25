package java.awt.event;

import java.awt.Component;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class MouseWheelEvent extends MouseEvent
{
	public static final int WHEEL_UNIT_SCROLL = 0;
	public static final int WHEEL_BLOCK_SCROLL = 1;
	public static final int WHEEL_DELTA = 120;

	private int rotation, delta;

	public MouseWheelEvent(Component source, int x, int y, int rotation, int modifiers)
	{
		super(source, MOUSE_WHEEL, x, y, NOBUTTON, modifiers);
		this.rotation = rotation;
		delta = rotation * WHEEL_DELTA;
	}

	public void reset(int x, int y, int rotation, int delta, int modifiers)
	{
		super.reset(MOUSE_WHEEL, x, y, NOBUTTON, modifiers, 0, 0);
		this.rotation = rotation;
		this.delta = delta;
	}

	public int getScrollType()
	{
		return WHEEL_UNIT_SCROLL;
	}

	public int getScrollAmount()
	{
		return 1;
	}

	public int getWheelRotation()
	{
		return rotation;
	}

	public double getPreciseWheelRotation()
	{
		return (double) delta / WHEEL_DELTA;
	}

	public int getUnitsToScroll()
	{
		return rotation;
	}
}

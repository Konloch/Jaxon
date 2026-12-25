package java.awt.event;

import java.awt.Component;

/**
 * A pointer keeps its ID from press until release or cancellation.
 * Coordinates are in the frame's logical client area.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class TouchEvent extends InputEvent
{
	public static final int TOUCH_PRESSED = 1500;
	public static final int TOUCH_MOVED = 1501;
	public static final int TOUCH_RELEASED = 1502;
	public static final int TOUCH_CANCELLED = 1503;

	private int pointerId, x, y;

	public TouchEvent(Component source, int id, int pointerId, int x, int y)
	{
		super(source, id, 0);
		this.pointerId = pointerId;
		this.x = x;
		this.y = y;
	}

	public void reset(int id, int pointerId, int x, int y)
	{
		super.reset(id, 0);
		this.pointerId = pointerId;
		this.x = x;
		this.y = y;
	}

	public int getPointerId()
	{
		return pointerId;
	}

	public int getX()
	{
		return x;
	}

	public int getY()
	{
		return y;
	}
}

package java.awt.event;

import java.awt.Component;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class MouseEvent extends InputEvent
{
	public static final int MOUSE_CLICKED = 500;
	public static final int MOUSE_PRESSED = 501;
	public static final int MOUSE_RELEASED = 502;
	public static final int MOUSE_MOVED = 503;
	public static final int MOUSE_ENTERED = 504;
	public static final int MOUSE_EXITED = 505;
	public static final int MOUSE_DRAGGED = 506;

	public static final int NOBUTTON = 0;
	public static final int BUTTON1 = 1;
	public static final int BUTTON2 = 2;
	public static final int BUTTON3 = 3;

	private int x, y, button, dx, dy;

	public MouseEvent(Component source, int id, int x, int y, int button)
	{
		this(source, id, x, y, button, 0);
	}

	public MouseEvent(Component source, int id, int x, int y, int button, int modifiers)
	{
		this(source, id, x, y, button, modifiers, 0, 0);
	}

	public MouseEvent(Component source, int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		super(source, id, modifiers);
		this.x = x;
		this.y = y;
		this.button = button;
		this.dx = dx;
		this.dy = dy;
	}

	public void reset(int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		super.reset(id, modifiers);
		this.x = x;
		this.y = y;
		this.button = button;
		this.dx = dx;
		this.dy = dy;
	}

	public int getX()
	{
		return x;
	}

	public int getY()
	{
		return y;
	}

	public int getButton()
	{
		return button;
	}

	public int getDeltaX()
	{
		return dx;
	}

	public int getDeltaY()
	{
		return dy;
	}
}

package java.awt.event;

import java.awt.Window;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class WindowEvent extends ComponentEvent
{
	public static final int WINDOW_OPENED = 200;
	public static final int WINDOW_CLOSING = 201;
	public static final int WINDOW_CLOSED = 202;
	public static final int WINDOW_ICONIFIED = 203;
	public static final int WINDOW_DEICONIFIED = 204;
	public static final int WINDOW_ACTIVATED = 205;
	public static final int WINDOW_DEACTIVATED = 206;

	public WindowEvent(Window source, int id)
	{
		super(source, id);
	}

	public Window getWindow()
	{
		return (Window) getComponent();
	}
}

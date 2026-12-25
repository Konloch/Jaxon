package java.awt;

import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowEvent;
import java.platform.WindowSystem;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Frame extends Window
{
	private String title;
	private boolean closing;

	public Frame()
	{
		this("");
	}

	public Frame(String title)
	{
		setTitle(title);
	}

	@Override
	protected String themeName()
	{
		return "Frame";
	}

	public String getTitle()
	{
		return title;
	}

	public void setTitle(String title)
	{
		this.title = title == null ? "" : title;

		if (isVisible())
			WindowSystem.setTitle(this.title);
	}

	@Override
	public void setSize(int width, int height)
	{
		if (getWidth() == width && getHeight() == height)
			return;

		if (isVisible())
			WindowSystem.resize(width, height);

		dispatchResize(width, height);
	}

	@Override
	public void setVisible(boolean visible)
	{
		if (isVisible() == visible)
			return;

		if (!visible)
		{
			dispose();
			return;
		}

		if (getWidth() == 0 || getHeight() == 0)
			pack();

		WindowSystem.open(this, title, getWidth(), getHeight());
		super.setVisible(true);

		if (isVisible())
			windowChanged(WindowEvent.WINDOW_OPENED);
	}

	// Schedule browser frames or enter the desktop message loop.
	public void run()
	{
		if (!isVisible())
			throw new IllegalStateException("Frame is not visible");

		WindowSystem.run();
	}

	@Override
	public void dispose()
	{
		if (!isVisible())
			return;

		cancelTouches();

		if (!isVisible())
			return;

		WindowSystem.close();
		super.setVisible(false);
		dispatchFocus(false);
		windowChanged(WindowEvent.WINDOW_CLOSED);
	}

	public void dispatchFrame()
	{
		if (canvas != null)
			canvas.repaint();
		else
			repaint();
	}

	public void dispatchResize(int width, int height)
	{
		super.setSize(width, height);

		if (canvas != null)
			canvas.setSize(width, height);
	}

	public void dispatchClose()
	{
		if (closing || !isVisible())
			return;

		closing = true;

		try
		{
			windowChanged(WindowEvent.WINDOW_CLOSING);
			dispose();
		}
		finally
		{
			closing = false;
		}
	}

	public void dispatchFocus(boolean focused)
	{
		if (!focused)
			cancelTouches();

		if (hasFocus() == focused)
			return;

		focusChanged(focused);

		if (canvas != null)
			canvas.focusChanged(focused);

		windowChanged(focused ? WindowEvent.WINDOW_ACTIVATED : WindowEvent.WINDOW_DEACTIVATED);
	}

	public boolean dispatchKey(int id, int code, int character, int modifiers)
	{
		if (canvas != null && canvas.isShowing() && canvas.key(id, code, character, modifiers))
			return true;

		return isVisible() && key(id, code, character, modifiers);
	}

	public boolean dispatchWheel(int x, int y, int steps)
	{
		return dispatchWheel(x, y, steps * MouseWheelEvent.WHEEL_DELTA, 0);
	}

	public boolean dispatchWheel(int x, int y, int delta, int modifiers)
	{
		if (delta == 0)
			return false;

		if (canvas != null && canvas.isShowing() && canvas.wheel(x, y, delta, modifiers))
			return true;

		return isVisible() && wheel(x, y, delta, modifiers);
	}

	@Override
	void touch(int id, int pointerId, int x, int y)
	{
		if (canvas != null && canvas.isShowing())
			canvas.touch(id, pointerId, x, y);

		if (isVisible())
			super.touch(id, pointerId, x, y);
	}

	public void dispatchMouse(int id, int x, int y, int button, int modifiers)
	{
		dispatchMouse(id, x, y, button, modifiers, 0, 0);
	}

	public void dispatchMouse(int id, int x, int y, int button, int modifiers, int dx, int dy)
	{
		if (canvas != null && canvas.isShowing())
			canvas.mouse(id, x, y, button, modifiers, dx, dy);

		if (isVisible())
			mouse(id, x, y, button, modifiers, dx, dy);
	}
}

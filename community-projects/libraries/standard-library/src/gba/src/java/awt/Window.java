package java.awt;

import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class Window extends Component
{
	Canvas canvas;
	private final Listeners listeners = new Listeners();
	private final WindowEvent event = new WindowEvent(this, 0);

	protected Window()
	{
		visible = false;
	}

	public Component add(Component component)
	{
		if (!(component instanceof Canvas))
			rte.DynamicRuntime.rtError();

		if (canvas != null || component.parent != null)
			rte.DynamicRuntime.rtError();

		canvas = (Canvas) component;
		canvas.parent = this;

		if (getWidth() > 0 && getHeight() > 0)
			canvas.setSize(getWidth(), getHeight());

		return canvas;
	}

	public void remove(Component component)
	{
		if (canvas != null && component == canvas)
		{
			canvas.parent = null;
			canvas = null;
		}
	}

	public void pack()
	{
		if (canvas != null)
			setSize(canvas.getPreferredSize());
	}

	@Override
	public boolean isShowing()
	{
		return isVisible();
	}

	public void addWindowListener(WindowListener listener)
	{
		if (listener != null)
			listeners.add(listener);
	}

	public void removeWindowListener(WindowListener listener)
	{
		listeners.remove(listener);
	}

	void windowChanged(int id)
	{
		for (int i = 0; i < listeners.size(); i++)
		{
			WindowListener listener = (WindowListener) listeners.get(i);
			event.reset(id);

			if (id == WindowEvent.WINDOW_OPENED)
				listener.windowOpened(event);
			else if (id == WindowEvent.WINDOW_CLOSING)
				listener.windowClosing(event);
			else if (id == WindowEvent.WINDOW_CLOSED)
				listener.windowClosed(event);
			else if (id == WindowEvent.WINDOW_ACTIVATED)
				listener.windowActivated(event);
			else if (id == WindowEvent.WINDOW_DEACTIVATED)
				listener.windowDeactivated(event);
		}
	}

	public abstract void dispose();
}

package java.awt;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class ActionListeners
{
	private final Listeners listeners = new Listeners();
	private final ActionEvent event;

	ActionListeners(Component source)
	{
		event = new ActionEvent(source, ActionEvent.ACTION_PERFORMED, null);
	}

	void add(ActionListener listener)
	{
		if (listener != null)
			listeners.add(listener);
	}

	void remove(ActionListener listener)
	{
		listeners.remove(listener);
	}

	void fire(String command)
	{
		event.set(command);

		for (int i = 0; i < listeners.size(); i++)
		{
			ActionListener listener = (ActionListener) listeners.get(i);
			listener.actionPerformed(event);
		}
	}
}

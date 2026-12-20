package java.awt.event;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class ActionEvent
{
	public static final int ACTION_PERFORMED = 1001;

	private final Object source;
	private final int id;
	private String command;

	public ActionEvent(Object source, int id, String command)
	{
		this.source = source;
		this.id = id;
		this.command = command;
	}

	public Object getSource()
	{
		return source;
	}

	public int getID()
	{
		return id;
	}

	public String getActionCommand()
	{
		return command;
	}

	public void set(String command)
	{
		this.command = command;
	}
}

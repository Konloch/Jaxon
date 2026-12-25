package java.awt.event;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class TextEvent
{
	public static final int TEXT_VALUE_CHANGED = 900;

	private final Object source;
	private final int id;

	public TextEvent(Object source, int id)
	{
		this.source = source;
		this.id = id;
	}

	public Object getSource()
	{
		return source;
	}

	public int getID()
	{
		return id;
	}
}

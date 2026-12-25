package java.awt.event;

import java.awt.Scrollbar;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class AdjustmentEvent
{
	public static final int ADJUSTMENT_VALUE_CHANGED = 601;
	public static final int UNIT_INCREMENT = 1, UNIT_DECREMENT = 2;
	public static final int BLOCK_DECREMENT = 3, BLOCK_INCREMENT = 4;
	public static final int TRACK = 5;

	private final Scrollbar source;
	private final int id;
	private int type, value;

	public AdjustmentEvent(Scrollbar source, int id, int type, int value)
	{
		this.source = source;
		this.id = id;
		set(type, value);
	}

	public Object getSource()
	{
		return source;
	}

	public Scrollbar getAdjustable()
	{
		return source;
	}

	public int getID()
	{
		return id;
	}

	public int getAdjustmentType()
	{
		return type;
	}

	public int getValue()
	{
		return value;
	}

	public void set(int type, int value)
	{
		this.type = type;
		this.value = value;
	}
}

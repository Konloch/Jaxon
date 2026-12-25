package java.awt;

import java.awt.event.AdjustmentEvent;
import java.awt.event.AdjustmentListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Scrollbar extends Widget
{
	public static final int HORIZONTAL = 0, VERTICAL = 1;

	private final Listeners adjustments = new Listeners();
	private final AdjustmentEvent event = new AdjustmentEvent(this, AdjustmentEvent.ADJUSTMENT_VALUE_CHANGED, AdjustmentEvent.TRACK, 0);
	private final int orientation, min, max, extent;
	private int value, unit = 1;

	public Scrollbar(int orientation, int value, int extent, int min, int max)
	{
		if (min == 0x7FFFFFFF)
			min--;

		if (max <= min)
			max = min + 1;

		if (max - min < 0)
			max = min + 0x7FFFFFFF;

		this.orientation = orientation;
		this.min = min;
		this.max = max;
		this.extent = Math.max(1, Math.min(extent, max - min));
		setValue(value);
	}

	public int getOrientation()
	{
		return orientation;
	}

	public int getMinimum()
	{
		return min;
	}

	public int getMaximum()
	{
		return max;
	}

	public int getVisibleAmount()
	{
		return extent;
	}

	public int getValue()
	{
		return value;
	}

	public void setValue(int value)
	{
		this.value = Math.max(min, Math.min(max - extent, value));
	}

	public void setUnitIncrement(int unit)
	{
		this.unit = Math.max(1, unit);
	}

	public int getUnitIncrement()
	{
		return unit;
	}

	public void addAdjustmentListener(AdjustmentListener listener)
	{
		if (listener != null)
			adjustments.add(listener);
	}

	public void removeAdjustmentListener(AdjustmentListener listener)
	{
		adjustments.remove(listener);
	}

	private void adjust(int next, int type)
	{
		int previous = value;
		setValue(next);

		if (value == previous)
			return;

		event.set(type, value);

		for (int i = 0; i < adjustments.size(); i++)
		{
			AdjustmentListener listener = (AdjustmentListener) adjustments.get(i);
			listener.adjustmentValueChanged(event);
		}
	}

	@Override
	boolean arrow(int delta)
	{
		if (delta < 0)
			adjust(value - Math.min(unit, value - min), AdjustmentEvent.UNIT_DECREMENT);
		else if (delta > 0)
			adjust(value + Math.min(unit, max - extent - value), AdjustmentEvent.UNIT_INCREMENT);

		return true;
	}

	@Override
	boolean scroll(int steps)
	{
		int previous = value;
		int distance = steps < 0 ? value - min : max - extent - value;

		if (steps < 0)
			adjust(steps < -(distance / unit) ? min : value + steps * unit, AdjustmentEvent.UNIT_DECREMENT);
		else
			adjust(steps > distance / unit ? max - extent : value + steps * unit, AdjustmentEvent.UNIT_INCREMENT);

		if (value == previous)
			return false;

		changed();
		return true;
	}

	@Override
	void press(int x, int y)
	{
		drag(x, y);
	}

	@Override
	void drag(int x, int y)
	{
		int span = (orientation == HORIZONTAL ? w : h) - 9;
		if (span <= 0)
			return;

		int offset = (orientation == HORIZONTAL ? x - this.x : y - this.y) - 4;
		offset = Math.max(0, Math.min(span, offset));
		adjust(min + scale(offset, max - extent - min, span), AdjustmentEvent.TRACK);
	}

	private static int scale(int offset, int length, int range)
	{
		if (range <= 0 || length <= 0 || offset <= 0)
			return 0;

		if (offset <= (0x7FFFFFFF - range / 2) / length)
			return (offset * length + range / 2) / range;

		// Accumulate the quotient and remainder without a 64-bit multiply or divide.
		int value = 0, remainder = 0;
		for (int bit = 0x40000000; bit != 0; bit >>= 1)
		{
			value *= 2;
			if (remainder >= range - remainder)
			{
				remainder -= range - remainder;
				value++;
			}
			else
				remainder *= 2;

			if ((length & bit) == 0)
				continue;

			if (remainder >= range - offset)
			{
				remainder -= range - offset;
				value++;
			}
			else
				remainder += offset;
		}

		return remainder >= range - remainder ? value + 1 : value;
	}

	@Override
	protected String themeName()
	{
		return "Scrollbar";
	}

	@Override
	public void paint(Graphics g)
	{
		int range = max - extent - min;
		Theme theme = getTheme();
		Color color = pressed ? theme.getHighlight() : theme.getColor("thumb");
		Color track = theme.getColor("track");

		if (orientation == HORIZONTAL)
		{
			int left = x + scale(value - min, w - 9, range);
			fill(g, track, x, y + (h - 3) / 2, w, 3);
			box(g, color, left, y, 9, h);
		}
		else
		{
			int top = y + scale(value - min, h - 9, range);
			fill(g, track, x + (w - 3) / 2, y, 3, h);
			box(g, color, x, top, w, 9);
		}
	}
}

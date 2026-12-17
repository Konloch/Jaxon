package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class FloatingPoint
{
	public static float remainder(float value, float divisor)
	{
		return (float) remainder((double) value, (double) divisor);
	}

	public static double remainder(double value, double divisor)
	{
		if (value - value != 0.0 || divisor != divisor || divisor == 0.0)
			return 0.0 / 0.0;

		boolean negative = value < 0.0;

		if (negative)
			value = -value;

		if (divisor < 0.0)
			divisor = -divisor;

		// Powers of two keep each subtraction exact even if value / divisor overflows.
		double step = divisor;
		while (step + step <= value)
			step += step;

		while (true)
		{
			if (value >= step)
				value -= step;

			if (step == divisor)
				break;

			step *= 0.5;
		}

		return negative ? -value : value;
	}
}

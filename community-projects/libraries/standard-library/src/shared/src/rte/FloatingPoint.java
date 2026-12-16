package rte;

public class FloatingPoint
{
	private static final long INFINITY_BITS = 0x7FF0000000000000L;

	public static float remainder(float value, float divisor)
	{
		return (float) remainder((double) value, (double) divisor);
	}

	public static double remainder(double value, double divisor)
	{
		long bits = Double.doubleToRawLongBits(value);
		long magnitude = bits & Long.MAX_VALUE;
		long other = Double.doubleToRawLongBits(divisor) & Long.MAX_VALUE;

		if (magnitude >= INFINITY_BITS || other == 0 || other > INFINITY_BITS)
			return Double.longBitsToDouble(0x7FF8000000000000L);

		if (magnitude < other)
			return value;

		value = Double.longBitsToDouble(magnitude);
		divisor = Double.longBitsToDouble(other);

		// Scale by powers of two so even a quotient larger than a long stays exact.
		double step = divisor;
		while (step <= value - step)
			step *= 2.0;

		while (true)
		{
			if (value >= step)
				value -= step;

			if (step == divisor)
				break;

			step *= 0.5;
		}

		return bits < 0 ? -value : value;
	}
}

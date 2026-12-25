package java.lang;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class NativeMath extends PortableMath
{
	static double sqrt(double nr)
	{
		long bits = Double.doubleToRawLongBits(nr);

		if ((bits & Long.MAX_VALUE) == 0 || bits == 0x7FF0000000000000L)
			return nr;

		if (bits < 0 || bits > 0x7FF0000000000000L)
			return Double.longBitsToDouble(0x7FF8000000000000L);

		int exponent = (int) (bits >>> 52) - 1023;
		long mantissa = bits & 0xFFFFFFFFFFFFFL;

		if (exponent == -1023)
		{
			exponent++;
			while (mantissa < 0x10000000000000L)
			{
				mantissa <<= 1;
				exponent--;
			}
		}
		else
			mantissa |= 0x10000000000000L;

		if ((exponent & 1) != 0)
			mantissa <<= 1;

		// Bring down two bits for each bit of the square root.
		long root = 0, remainder = 0;
		for (int i = 0; i < 53; i++)
		{
			remainder = (remainder << 2) | ((mantissa >>> 52) & 3);
			mantissa <<= 2;
			root <<= 1;
			long trial = (root << 1) + 1;

			if (remainder >= trial)
			{
				remainder -= trial;
				root++;
			}
		}

		if (remainder > root)
			root++;

		return Double.longBitsToDouble(((long) ((exponent >> 1) + 1022) << 52) + root);
	}

	static double abs(double nr)
	{
		return Double.longBitsToDouble(Double.doubleToRawLongBits(nr) & Long.MAX_VALUE);
	}
}

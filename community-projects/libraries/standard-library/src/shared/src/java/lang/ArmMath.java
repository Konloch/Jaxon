package java.lang;

/**
 * @author Konloch
 * @author S. Frenz
 * @since 7/21/2024
 */
class ArmMath
{
	private static final int WORD_MASK = 0xFFFFFFF;
	private static final long PAIR_MASK = 0xFFFFFFFFFFFFFFL;
	private static final double PAIR_SCALE = 1.0 / 72057594037927936.0;

	// Base 2^28 digits of 2/pi. The three leading zeros put the binary point
	// at index two and allow for the smallest input that needs reduction.
	private static final int[] TWO_OVER_PI = {
			0, 0, 0, 0xA2F9836, 0xE4E4415, 0x29FC275, 0x7D1F534, 0xDDC0DB6,
			0x295993C, 0x439041F, 0xE5163AB, 0xDEBBC56, 0x1B7246E, 0x3A424DD, 0x2E00649, 0x2EEA09D,
			0x1921CFE, 0x1DEB1CB, 0x129A73E, 0xE88235F, 0x52EBB44, 0x84E99C7, 0x026B45F, 0x7E41399,
			0x1D63983, 0x5339F49, 0xC845F8B, 0xBDF9283, 0xB1FF897, 0xFFDE059, 0x80FEF2F, 0x118B5A0,
			0xA6D1F6D, 0x367ECF2, 0x7CB09B7, 0x4F463F6, 0x69E5FEA, 0x2D7527B, 0xAC7EBE5, 0xF17B3D0,
			0x739F78A, 0x5292EA6, 0xBFB5FB1, 0x1F8D5D0, 0x8560330, 0x46FC7B6
	};

	static double tan(double nr)
	{
		long bits = Double.doubleToRawLongBits(nr);
		long magnitude = bits & Long.MAX_VALUE;

		if (magnitude >= 0x7FF0000000000000L)
			return Double.longBitsToDouble(0x7FF8000000000000L);

		if (magnitude < 0x3E40000000000000L)
			return nr;

		boolean reduce = magnitude > 0x3FE921FB54442D18L;
		boolean reciprocal = false;
		double angleError = 0.0;

		if (reduce)
		{
			// Align the significand with the table. Only the parity and fraction
			// of nr * 2/pi are needed, even for the largest finite double.
			int exponent = (int) (magnitude >>> 52) - 1075 + 56;
			int index = exponent / 28;
			int shift = exponent % 28;
			long mantissa = (magnitude & 0xFFFFFFFFFFFFFL) | 0x10000000000000L;
			long first = (mantissa << shift) & WORD_MASK;
			long second = (mantissa >>> (28 - shift)) & WORD_MASK;
			long third = mantissa >>> (56 - shift);

			// Keep six fractional words and use one more for the carry.
			long high = 0, middle = 0, low = 0, carry = 0;
			for (int i = index + 7; i > index; i--)
			{
				long value = first * TWO_OVER_PI[i] + second * TWO_OVER_PI[i + 1] + third * TWO_OVER_PI[i + 2] + carry;
				carry = value >>> 28;
				low = (low >>> 28) | ((middle & WORD_MASK) << 28);
				middle = (middle >>> 28) | ((high & WORD_MASK) << 28);
				high = (high >>> 28) | ((value & WORD_MASK) << 28);
			}

			// Choose the nearest multiple of pi/2. Complement before conversion
			// to retain the distance to a pole when the fraction is close to one.
			long quadrant = first * TWO_OVER_PI[index] + second * TWO_OVER_PI[index + 1] + third * TWO_OVER_PI[index + 2] + carry;
			boolean roundUp = high >= 0x80000000000000L;

			if (roundUp)
			{
				high = PAIR_MASK - high;
				middle = PAIR_MASK - middle;
				low = PAIR_MASK - low;
				quadrant++;
			}

			// Split the leading 56 bits before converting them to double.
			double head = (high & ~WORD_MASK) * PAIR_SCALE;
			double tail = ((high & WORD_MASK) + (middle + low * PAIR_SCALE) * PAIR_SCALE) * PAIR_SCALE;
			double fraction = head + tail;
			double halfPi = Math.PI * 0.5;
			nr = fraction * halfPi;
			angleError = Math.productError(fraction, halfPi, nr) + ((head - fraction) + tail) * halfPi
					+ fraction * 6.123233995736766E-17;

			if (roundUp != (bits < 0))
			{
				nr = -nr;
				angleError = -angleError;
			}

			reciprocal = (quadrant & 1) != 0;
		}

		// Keep the division and subtraction residuals through the continued fraction.
		double square = nr * nr;
		double squareError = Math.productError(nr, nr, square);
		double denominator = 21.0, error = 0.0;
		for (int i = 19; i > 0; i -= 2)
		{
			double quotient = square / denominator;
			double product = quotient * denominator;
			double remainder = square - product - Math.productError(quotient, denominator, product);
			double correction = (remainder + squareError - quotient * error) / denominator;
			denominator = i - quotient;
			error = ((i - denominator) - quotient) - correction;
		}

		double numerator = reciprocal ? -denominator : nr;
		double divisor = reciprocal ? nr : denominator;
		double result = numerator / divisor;
		double product = result * divisor;
		double remainder = numerator - product - Math.productError(result, divisor, product);
		double correction = (remainder - (reciprocal ? error : result * error)) / divisor;

		return result + (correction + angleError * (1.0 + result * result));
	}

	@SJC.NoInline
	static double sqrt(double nr)
	{
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]
		MAGIC.inline32(0x1E61C000); //fsqrt d0,d0
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}

	@SJC.NoInline
	static double abs(double nr)
	{
		MAGIC.inline32(0xFD400BA0); //ldr d0,[x29,#16]
		MAGIC.inline32(0x1E60C000); //fabs d0,d0
		MAGIC.inline32(0xFD000BA0); //str d0,[x29,#16]

		return nr;
	}

	// The high part of ln(2) has enough trailing zeros for exact multiplication by scale.
	private static final double LN2_HIGH = 0.6931471803691238;
	private static final double LN2_LOW = 1.9082149292705877e-10;

	static double exp(double nr)
	{
		if (nr > 710.0)
			return Double.longBitsToDouble(0x7FF0000000000000L);

		if (nr < -746.0)
			return 0.0;

		int scale = (int) (nr / (LN2_HIGH + LN2_LOW) + (nr < 0.0 ? -0.5 : 0.5));
		double high = nr - scale * LN2_HIGH;
		double low = scale * LN2_LOW;
		double x = high - low;
		double result = Math.reducedExp(x, (high - x) - low);

		if (scale > 1023)
			return result * 2.0 * Double.longBitsToDouble(0x7FE0000000000000L);

		if (scale < -1022)
		{
			result *= Double.longBitsToDouble(0x3C90000000000000L);
			scale += 54;
		}

		return result * Double.longBitsToDouble((long) (scale + 1023) << 52);
	}

	static double ln(double nr)
	{
		if (nr == 0.0)
			return Double.longBitsToDouble(0xFFF0000000000000L);

		if (nr < 0.0)
			return Double.longBitsToDouble(0x7FF8000000000000L);

		long bits = Double.doubleToRawLongBits(nr);
		if ((bits & Long.MAX_VALUE) >= 0x7FF0000000000000L)
			return nr;

		int scale = 0;
		if (bits < 0x0010000000000000L)
		{
			bits = Double.doubleToRawLongBits(nr * 18014398509481984.0);
			scale = -54;
		}

		scale += (int) (bits >>> 52) - 1023;
		nr = Double.longBitsToDouble((bits & 0xFFFFFFFFFFFFFL) | 0x3FF0000000000000L);

		if (nr > 1.4142135623730951)
		{
			nr *= 0.5;
			scale++;
		}

		// As in Math.scaledPower, the normalized argument keeps |x| below 0.172.
		double numerator = nr - 1.0, denominator = nr + 1.0;
		double x = numerator / denominator;
		double product = x * denominator;
		double error = (numerator - product - Math.productError(x, denominator, product) - x * (nr - (denominator - 1.0))) / denominator;
		double square = x * x;
		double sum = 0.0;
		for (int i = 25; i >= 3; i -= 2)
			sum = 1.0 / i + square * sum;

		// Add the leading term separately so the tail survives rounding near one.
		double high = scale * LN2_HIGH;
		double result = high + 2.0 * x;
		double low = (high - result) + 2.0 * x + scale * LN2_LOW;
		return result + (low + 2.0 * (error + x * square * sum));
	}
}

package java.lang;

/**
 * @author Konloch
 * @author S. Frenz
 * @since 7/21/2024
 */
public class Math
{
	public final static double PI = 3.141592653589793238;
	private static final long INFINITY_BITS = 0x7FF0000000000000L;
	private static final int FLOAT_INFINITY_BITS = 0x7F800000;
	private static final double LN2 = 0.6931471805599453;
	private static final double LN2_ERROR = 2.3190468138462996e-17;
	
	public static byte min(byte a, byte b)
	{
		return (a <= b) ? a : b;
	}
	
	public static short min(short a, short b)
	{
		return (a <= b) ? a : b;
	}
	
	public static int min(int a, int b)
	{
		return (a <= b) ? a : b;
	}
	
	public static long min(long a, long b)
	{
		return (a <= b) ? a : b;
	}
	
	public static double min(double a, double b)
	{
		long first = Double.doubleToRawLongBits(a);
		long second = Double.doubleToRawLongBits(b);

		if ((first & Long.MAX_VALUE) > INFINITY_BITS || (second & Long.MAX_VALUE) > INFINITY_BITS)
			return a + b;

		if (first == 0 && second == Long.MIN_VALUE)
			return b;

		return (a <= b) ? a : b;
	}
	
	public static float min(float a, float b)
	{
		int first = Float.floatToRawIntBits(a);
		int second = Float.floatToRawIntBits(b);

		if ((first & Integer.MAX_VALUE) > FLOAT_INFINITY_BITS || (second & Integer.MAX_VALUE) > FLOAT_INFINITY_BITS)
			return a + b;

		if (first == 0 && second == Integer.MIN_VALUE)
			return b;

		return (a <= b) ? a : b;
	}
	
	public static byte max(byte a, byte b)
	{
		return (a >= b) ? a : b;
	}
	
	public static short max(short a, short b)
	{
		return (a >= b) ? a : b;
	}
	
	public static int max(int a, int b)
	{
		return (a >= b) ? a : b;
	}
	
	public static long max(long a, long b)
	{
		return (a >= b) ? a : b;
	}
	
	public static double max(double a, double b)
	{
		long first = Double.doubleToRawLongBits(a);
		long second = Double.doubleToRawLongBits(b);

		if ((first & Long.MAX_VALUE) > INFINITY_BITS || (second & Long.MAX_VALUE) > INFINITY_BITS)
			return a + b;

		if (first == Long.MIN_VALUE && second == 0)
			return b;

		return (a >= b) ? a : b;
	}
	
	public static float max(float a, float b)
	{
		int first = Float.floatToRawIntBits(a);
		int second = Float.floatToRawIntBits(b);

		if ((first & Integer.MAX_VALUE) > FLOAT_INFINITY_BITS || (second & Integer.MAX_VALUE) > FLOAT_INFINITY_BITS)
			return a + b;

		if (first == Integer.MIN_VALUE && second == 0)
			return b;

		return (a >= b) ? a : b;
	}
	
	public static int round(float nr)
	{
		long value = round((double) nr);

		if (value > Integer.MAX_VALUE)
			return Integer.MAX_VALUE;

		if (value < Integer.MIN_VALUE)
			return Integer.MIN_VALUE;

		return (int) value;
	}

	public static long round(double nr)
	{
		long bits = Double.doubleToRawLongBits(nr);
		long magnitude = bits & Long.MAX_VALUE;

		if (magnitude > INFINITY_BITS)
			return 0L;

		if (magnitude >= 0x43E0000000000000L)
			return bits < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;

		// Adding 0.5 first can round the predecessor of 0.5 up to 1.0.
		long value = (long) nr;
		double fraction = nr - (double) value;

		if (fraction >= 0.5)
			return value + 1;

		return fraction < -0.5 ? value - 1 : value;
	}

	public static double floor(double nr)
	{
		long magnitude = Double.doubleToRawLongBits(nr) & Long.MAX_VALUE;

		if (magnitude == 0 || magnitude >= 0x4330000000000000L)
			return nr;

		double value = (double) (long) nr;
		return nr < value ? value - 1.0 : value;
	}

	public static double ceil(double nr)
	{
		return -floor(-nr);
	}

	public static double rint(double nr)
	{
		long bits = Double.doubleToRawLongBits(nr);
		long magnitude = bits & Long.MAX_VALUE;

		if (magnitude >= 0x4330000000000000L)
			return nr;

		double value = Double.longBitsToDouble(magnitude);
		long whole = (long) value;
		double fraction = value - (double) whole;

		if (fraction > 0.5 || fraction == 0.5 && (whole & 1) != 0)
			whole++;

		return bits < 0 ? -(double) whole : (double) whole;
	}

	public static double tan(double nr)
	{
		return NativeMath.tan(nr);
	}
	
	public static double sqrt(double nr)
	{
		return NativeMath.sqrt(nr);
	}
	
	public static double exp(double nr)
	{
		long bits = Double.doubleToRawLongBits(nr);

		if ((bits & Long.MAX_VALUE) >= INFINITY_BITS)
			return bits == 0xFFF0000000000000L ? 0.0 : nr;

		return NativeMath.exp(nr);
	}
	
	public static double ln(double nr)
	{
		return NativeMath.ln(nr);
	}

	public static double log(double nr)
	{
		return ln(nr);
	}
	
	public static double pow(double nr, double exp)
	{
		long exponent = Double.doubleToRawLongBits(exp) & Long.MAX_VALUE;

		if (exponent == 0)
			return 1.0;

		long magnitude = Double.doubleToRawLongBits(nr) & Long.MAX_VALUE;

		if (magnitude > INFINITY_BITS || exponent > INFINITY_BITS)
			return nr + exp;

		// At 2^63 and above every finite exponent is even and every magnitude
		// other than one overflows or underflows.
		if (exponent >= 0x43E0000000000000L)
		{
			nr = abs(nr);

			if (nr == 1.0)
				return exponent == INFINITY_BITS ? Double.longBitsToDouble(0x7FF8000000000000L) : 1.0;

			return (nr > 1.0) == (exp > 0.0) ? Double.longBitsToDouble(INFINITY_BITS) : 0.0;
		}

		long power = (long) exp;

		if (exp == (double) power)
		{
			if (magnitude == 0 || magnitude == INFINITY_BITS)
			{
				if ((power & 1) == 0)
					nr = abs(nr);

				return power < 0 ? 1.0 / nr : nr;
			}

			if (power == 2)
				return nr * nr;

			// Repeated squaring magnifies the error in the first square at large exponents.
			// Keep the sign separate so negative bases also use the scaled calculation.
			if (power > -64 && power < 64)
			{
				double value = integerPower(nr, power);

				// Near underflow the partial products of the rounding correction lose precision.
				if (power == 1 || power == -1 || (Double.doubleToRawLongBits(value) & Long.MAX_VALUE) >= 0x0030000000000000L)
					return value;
			}

			double result = scaledPower(abs(nr), exp);
			return nr < 0.0 && (power & 1) != 0 ? -result : result;
		}

		if (magnitude == 0 || magnitude == INFINITY_BITS)
		{
			nr = abs(nr);
			return exp < 0.0 ? 1.0 / nr : nr;
		}

		if (nr < 0.0)
			return Double.longBitsToDouble(0x7FF8000000000000L);

		if (exp == 0.5)
			return sqrt(nr);

		return scaledPower(nr, exp);
	}

	private static double scaledPower(double nr, double exponent)
	{
		// Normalize to [1/sqrt(2), sqrt(2)] so |(nr - 1) / (nr + 1)| stays below 0.172.
		long bits = Double.doubleToRawLongBits(nr);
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

		// Keep the low part of log(nr) until after multiplication by the exponent.
		double numerator = nr - 1.0, denominator = nr + 1.0;
		double x = numerator / denominator;
		double product = x * denominator;
		double xError = (numerator - product - productError(x, denominator, product) - x * (nr - (denominator - 1.0))) / denominator;
		double square = x * x;
		double squareError = productError(x, x, square) + 2.0 * x * xError;
		double log = scale * LN2;
		double error = productError(scale, LN2, log) + scale * LN2_ERROR;

		// log(nr) = 2 * (x + x^3/3 + x^5/5 + ...).
		double power = 2.0 * x, powerError = 2.0 * xError;
		for (int i = 1; i <= 29; i += 2)
		{
			double term = power / i;
			product = term * i;
			double sum = log + term;
			error += (log - sum) + term + (power - product - productError(term, i, product) + powerError) / i;
			log = sum;

			product = power * square;
			powerError = productError(power, square, product) + power * squareError + powerError * square;
			power = product;
		}

		product = exponent * log;

		if (product > 710.0)
			return Double.longBitsToDouble(INFINITY_BITS);

		if (product < -746.0)
			return 0.0;

		// Subtract the nearest multiple of log(2) before rounding the argument to exp.
		error = productError(exponent, log, product) + exponent * error;
		scale = (int) (product / LN2 + (product < 0.0 ? -0.5 : 0.5));
		double multiple = scale * LN2;
		error -= productError(scale, LN2, multiple) + scale * LN2_ERROR;
		double result = reducedExp(product - multiple, error);

		if (scale > 1023)
			return result * 2.0 * Double.longBitsToDouble(0x7FE0000000000000L);

		if (scale < -1022)
		{
			result *= Double.longBitsToDouble(0x3C90000000000000L);
			scale += 54;
		}

		return result * Double.longBitsToDouble((long) (scale + 1023) << 52);
	}
	
	static double reducedExp(double high, double low)
	{
		// The argument is within half of ln(2). Keep its low part through the
		// expansion 1 + x * (1 + x/2 * (1 + x/3 * ...)) until the final rounding.
		double value = 1.0, error = 0.0;
		for (int i = 18; i > 0; i--)
		{
			double product = value * high;
			double quotient = product / i;
			double scaled = quotient * i;
			double remainder = product - scaled - productError(quotient, i, scaled);
			error = (remainder + productError(value, high, product) + value * low + error * high) / i;

			value = 1.0 + quotient;
			error += (1.0 - value) + quotient;
		}

		return value + error;
	}

	private static double integerPower(double nr, long power)
	{
		if (power == 1)
			return nr;

		double error = 0.0;

		if (power < 0)
		{
			double inverse = 1.0 / nr;

			if (power == -1)
				return inverse;

			if ((Double.doubleToRawLongBits(inverse) & Long.MAX_VALUE) == INFINITY_BITS)
				return (power & 1) == 0 ? abs(inverse) : inverse;

			// Carry the rounding error in the reciprocal through the squarings.
			double product = nr * inverse;
			error = (1.0 - product - productError(nr, inverse, product)) / nr;
			nr = inverse;
			power = -power;
		}

		double result = 1.0, resultError = 0.0;
		while (power != 0)
		{
			if ((power & 1) != 0)
			{
				double product = result * nr;
				long bits = Double.doubleToRawLongBits(product) & Long.MAX_VALUE;

				if (bits == 0 || bits == INFINITY_BITS)
					return product;

				double correction = productError(result, nr, product) + result * error + nr * resultError;
				result = product + correction;
				resultError = (product - result) + correction;
			}

			power >>= 1;

			if (power == 0)
				break;

			double square = nr * nr;
			long bits = Double.doubleToRawLongBits(square);

			if (bits == 0 || bits == INFINITY_BITS)
				return result * square;

			double correction = productError(nr, nr, square) + 2.0 * nr * error;
			nr = square + correction;
			error = (square - nr) + correction;
		}

		return result;
	}

	static double productError(double a, double b, double product)
	{
		// The high parts have 26 significant bits each, so their product is exact.
		double highA = Double.longBitsToDouble(Double.doubleToRawLongBits(a) & ~0x7FFFFFFL);
		double highB = Double.longBitsToDouble(Double.doubleToRawLongBits(b) & ~0x7FFFFFFL);
		double lowA = a - highA, lowB = b - highB;

		return (highA * highB - product) + highA * lowB + lowA * highB + lowA * lowB;
	}

	public static int abs(int nr)
	{
		return nr < 0 ? -nr : nr;
	}

	public static long abs(long nr)
	{
		return nr < 0 ? -nr : nr;
	}

	public static float abs(float nr)
	{
		return Float.intBitsToFloat(Float.floatToRawIntBits(nr) & Integer.MAX_VALUE);
	}

	public static double abs(double nr)
	{
		return NativeMath.abs(nr);
	}
}

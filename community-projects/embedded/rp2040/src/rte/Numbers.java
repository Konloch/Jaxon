package rte;

/**
 * Software arithmetic for ARMv6-M. Floating point operands are raw IEEE
 * words. Finite significands use bit 55 for the leading one.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class Numbers
{
	private static final long ONE = 1L << 55;
	private static final long MAX = 0x7FFFFFFFFFFFFFFFL;

	private static long integer(long a, long b, int op)
	{
		if (op == '*')
		{
			long product = 0;
			while (b != 0)
			{
				if ((b & 1L) != 0)
					product += a;

				a <<= 1;
				b >>>= 1;
			}

			return product;
		}

		if (b == 0)
			DynamicRuntime.rtError();

		boolean negative = a < 0;
		long divisor = b < 0 ? -b : b;
		long quotient = negative ? -a : a;

		long remainder = 0;
		for (int bit = 0; bit < 64; bit++)
		{
			remainder = remainder << 1 | quotient >>> 63;
			quotient <<= 1;

			if (remainder < 0 || divisor > 0 && remainder >= divisor)
			{
				remainder -= divisor;
				quotient++;
			}
		}

		if (op == '%')
			return negative ? -remainder : remainder;

		return negative != (b < 0) ? -quotient : quotient;
	}

	private static long sticky(long value, int shift)
	{
		if (shift <= 0 || value == 0)
			return value;

		if (shift >= 64)
			return 1;

		return value >>> shift | (value << (64 - shift) == 0 ? 0L : 1L);
	}

	private static long pack(boolean negative, long value, int exponent, int type)
	{
		int bits = type == 5 ? 23 : 52;
		int bias = type == 5 ? 127 : 1023;
		long sign = negative ? type == 5 ? 0x80000000L : 0x8000000000000000L : 0L;

		if (value == 0)
			return sign;

		while (value < 0 || value >= ONE << 1)
		{
			value = sticky(value, 1);
			exponent++;
		}

		while (value < ONE)
		{
			value <<= 1;
			exponent--;
		}

		if (exponent > bias)
			return sign | (long) (bias + bias + 1) << bits;

		if (exponent < 1 - bias)
		{
			value = sticky(value, 1 - bias - exponent);
			exponent = 1 - bias;
		}

		// Round to nearest, ties to even. A carry also increments the exponent.
		int shift = 55 - bits;
		long half = 1L << (shift - 1);
		long fraction = value >>> shift;
		long lost = value & ((half << 1) - 1);

		if (lost > half || lost == half && (fraction & 1L) != 0)
			fraction++;

		return sign | ((long) (exponent + bias - 1) << bits) + fraction;
	}

	private static long convert(boolean negative, long value, int exponent, int to)
	{
		if (to == 5 || to == 9)
			return pack(negative, value, exponent, to);

		if (exponent < 0 || value == 0)
			return 0;

		long limit = to == 8 ? MAX : 0x7FFFFFFFL;

		if (exponent >= (to == 8 ? 63 : 31))
			return negative ? ~limit : limit;

		long result = exponent > 55 ? value << (exponent - 55) : value >>> (55 - exponent);
		return negative ? -result : result;
	}

	private static long compare(long a, long b, boolean left, boolean right, int op)
	{
		boolean equal = a == b && (left == right || a == 0);
		boolean less = !equal && (left != right ? left : left ? a > b : a < b);

		switch (op)
		{
			case 0x30:
				return equal ? 1L : 0L;
			case 0x31:
				return equal ? 0L : 1L;
			case 0x32:
				return less ? 1L : 0L;
			case 0x33:
				return less ? 0L : 1L;
			case 0x34:
				return less || equal ? 1L : 0L;
			default:
				return less || equal ? 0L : 1L;
		}
	}

	private static long product(long a, long b)
	{
		long lost = 0;
		long result = 0;
		for (int bit = 0; bit <= 55; bit++)
		{
			if (bit != 0)
			{
				lost |= result & 1L;
				result >>>= 1;
			}

			if ((b & 1L) != 0)
				result += a;

			b >>>= 1;
		}

		return result | lost;
	}

	private static long quotient(long a, long b)
	{
		long result = 0;
		for (int bit = 0; bit <= 55; bit++)
		{
			result <<= 1;

			if (a >= b)
			{
				a -= b;
				result++;
			}

			a <<= 1;
		}

		return a == 0 ? result : result | 1L;
	}

	@SJC.GenCode
	public static long calculate(long a, long b, int operation)
	{
		int type = operation >>> 8;
		int op = operation & 255;

		if (op < 10 && type != 5 && type != 9)
			return pack(a < 0, a < 0 ? -a : a, 55, op);

		if (type == 8)
			return integer(a, b, op);

		int bits = type == 5 ? 23 : 52;
		int bias = type == 5 ? 127 : 1023;
		long sign = type == 5 ? 0x80000000L : 0x8000000000000000L;
		long infinity = type == 5 ? 0x7F800000L : 0x7FF0000000000000L;
		long nan = infinity | 1L << (bits - 1);
		boolean left = (a & sign) != 0;
		boolean right = (b & sign) != 0;
		a &= sign - 1;
		b &= sign - 1;

		if (op < 10)
		{
			if (a > infinity)
				return op == 5 ? 0x7FC00000L : op == 9 ? 0x7FF8000000000000L : 0L;

			if (a == infinity)
				return convert(left, ONE, 2048, op);
		}
		else if (a > infinity || b > infinity)
			return op >= 0x30 ? op == 0x31 ? 1L : 0L : nan;
		else if (op >= 0x30)
			return compare(a, b, left, right, op);

		boolean negative = left != right;
		long resultSign = negative ? sign : 0L;

		if (op == '+' || op == '-')
		{
			if (op == '-')
				right = !right;

			if (a < b)
			{
				long temp = a;
				a = b;
				b = temp;
				boolean swap = left;
				left = right;
				right = swap;
			}

			if (a == infinity && b == infinity && left != right)
				return nan;

			if (left != right && a == b)
				return 0;

			if (a == infinity || b == 0)
				return left ? a | sign : a;
		}
		else if (op == '*')
		{
			if (a == infinity || b == infinity)
				return a == 0 || b == 0 ? nan : resultSign | infinity;

			if (a == 0 || b == 0)
				return resultSign;
		}
		else if (op == '/')
		{
			if (a == infinity && b == infinity || a == 0 && b == 0)
				return nan;

			if (a == infinity || b == 0)
				return resultSign | infinity;

			if (b == infinity || a == 0)
				return resultSign;
		}
		else if (op == '%')
		{
			if (a == infinity || b == 0)
				return nan;

			if (a < b)
				return left ? a | sign : a;
		}

		int x = (int) (a >>> bits);
		int y = (int) (b >>> bits);
		long mask = (1L << bits) - 1;
		a = (a & mask) << (55 - bits);
		b = (b & mask) << (55 - bits);

		if (x != 0)
			a |= ONE;
		else
			x = 1;

		if (y != 0)
			b |= ONE;
		else
			y = 1;

		x -= bias;
		y -= bias;

		while (a != 0 && a < ONE)
		{
			a <<= 1;
			x--;
		}

		if (op < 10)
			return convert(left, a, x, op);

		while (b < ONE)
		{
			b <<= 1;
			y--;
		}

		if (op == '*')
			return pack(negative, product(a, b), x + y, type);

		if (op == '/')
			return pack(negative, quotient(a, b), x - y, type);

		if (op == '%')
		{
			while (x > y)
			{
				if (a >= b)
					a -= b;

				a <<= 1;
				x--;
			}

			return pack(left, a >= b ? a - b : a, y, type);
		}

		b = sticky(b, x - y);
		return pack(left, left == right ? a + b : a - b, x, type);
	}
}

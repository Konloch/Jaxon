package rte;

/**
 * IEEE 754 arithmetic using only RV32IM and RV64IM integer operations.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class SoftFloat
{
	private static final long UNIT = 1L << 52;
	private static final int ADD = 0, SUB = 1, MUL = 2, DIV = 3, REM = 4, CMP = 5;

	private static long shift(long value, int distance)
	{
		if (distance >= 64)
			return value == 0 ? 0L : 1L;

		if (distance == 0)
			return value;

		// Preserve all discarded bits in the sticky bit.
		return (value >>> distance) | (value << (64 - distance) == 0 ? 0L : 1L);
	}

	private static long pack(long sign, int exponent, long value, int width)
	{
		if (value == 0)
			return sign;

		// Normalize with three extra bits for rounding.
		while (value >= UNIT << 4)
		{
			value = shift(value, 1);
			exponent++;
		}

		while (value < UNIT << 3)
		{
			value <<= 1;
			exponent--;
		}

		int bias = width == 32 ? 127 : 1023;
		int bits = width == 32 ? 23 : 52;
		int distance = 52 - bits;

		if (exponent < 1 - bias)
		{
			distance += 1 - bias - exponent;
			exponent = 1 - bias;
		}

		if (exponent > bias)
			return sign | ((long) (2 * bias + 1) << bits);

		value = shift(value, distance);
		long rounded = value >>> 3;

		if ((value & 7) > 4 || (value & 15) == 12)
			rounded++;

		// Add the implicit bit into the exponent, including a possible rounding carry.
		return sign | (((long) (exponent + bias - 1) << bits) + rounded);
	}

	private static long multiply(long a, long b)
	{
		// Form the exact 106-bit product with a split at bit 26.
		long lowA = a & 0x3FFFFFF, lowB = b & 0x3FFFFFF;
		long highA = a >>> 26, highB = b >>> 26;
		long middle = lowA * highB + lowB * highA;
		long low = lowA * lowB + ((middle & 0x3FFFFFF) << 26);
		long high = highA * highB + (middle >>> 26);
		return (high << 3) + shift(low, 49);
	}

	private static long divide(long a, long b)
	{
		long quotient = 0;
		for (int i = 0; i < 56; i++)
		{
			quotient <<= 1;

			if (a >= b)
			{
				a -= b;
				quotient++;
			}

			a <<= 1;
		}

		return a == 0 ? quotient : quotient | 1;
	}

	public static long binary(long a, long b, int op, int width)
	{
		int bits = width == 32 ? 23 : 52;
		int bias = width == 32 ? 127 : 1023;
		long infinity = (long) (2 * bias + 1) << bits;
		long nan = infinity | (1L << (bits - 1));
		long mask = 1L << (width - 1);
		long signA = a & mask, signB = b & mask;
		a &= mask - 1;
		b &= mask - 1;

		if (a > infinity || b > infinity)
			return op == CMP ? 2L : nan;

		if (op == CMP)
		{
			if (a == b && (signA == signB || a == 0))
				return 0;

			if (signA != signB)
				return signA == 0 ? 1L : -1L;

			return (a > b) == (signA == 0) ? 1L : -1L;
		}

		if (op == SUB)
			signB ^= mask;

		long sign = signA ^ signB;

		if (op == ADD || op == SUB)
		{
			if (a < b)
			{
				long swap = a;
				a = b;
				b = swap;
				signA = signB;
			}

			if (a == b && sign != 0)
				return a == infinity ? nan : 0L;

			if (a == infinity || b == 0)
				return signA | a;
		}
		else if (op == MUL)
		{
			if (a == infinity || b == infinity)
				return a == 0 || b == 0 ? nan : sign | infinity;

			if (a == 0 || b == 0)
				return sign;
		}
		else if (op == DIV)
		{
			if (a == b && (a == 0 || a == infinity))
				return nan;

			if (a == infinity || b == 0)
				return sign | infinity;

			if (a == 0 || b == infinity)
				return sign;
		}
		else if (op == REM)
		{
			if (a == infinity || b == 0)
				return nan;

			if (a < b)
				return signA | a;
		}

		int expA = (int) (a >>> bits), expB = (int) (b >>> bits);
		a = (a & ((1L << bits) - 1)) << (52 - bits);
		b = (b & ((1L << bits) - 1)) << (52 - bits);

		if (expA == 0)
		{
			expA++;
			while (a < UNIT)
			{
				a <<= 1;
				expA--;
			}
		}
		else
			a |= UNIT;

		if (expB == 0)
		{
			expB++;
			while (b < UNIT)
			{
				b <<= 1;
				expB--;
			}
		}
		else
			b |= UNIT;

		if (op == ADD || op == SUB)
		{
			a <<= 3;
			b = shift(b << 3, expA - expB);
			return pack(signA, expA - bias, sign == 0 ? a + b : a - b, width);
		}

		if (op == MUL)
			return pack(sign, expA + expB - 2 * bias, multiply(a, b), width);

		if (op == DIV)
		{
			if (a < b)
			{
				a <<= 1;
				expA--;
			}

			return pack(sign, expA - expB, divide(a, b), width);
		}

		while (expA > expB)
		{
			if (a >= b)
				a -= b;

			a <<= 1;
			expA--;
		}

		if (a >= b)
			a -= b;

		return pack(signA, expB - bias, a << 3, width);
	}

	public static long convert(long value, int from, int to)
	{
		int width = to == 5 ? 32 : 64;
		long mask = 1L << (width - 1);

		if (from == 4 || from == 8)
		{
			if (from == 4)
				value = (int) value;

			long sign = value < 0 ? mask : 0L;

			if (value < 0)
				value = -value;

			// The magnitude of Long.MIN_VALUE uses all 64 unsigned bits.
			if (value < 0 || value >= UNIT << 4)
				return pack(sign, 56, shift(value, 1), width);

			return pack(sign, 52, value << 3, width);
		}

		int bits = from == 5 ? 23 : 52;
		int bias = from == 5 ? 127 : 1023;
		long source = 1L << (from == 5 ? 31 : 63);
		long sign = (value & source) == 0 ? 0L : mask;
		value &= source - 1;
		int exponent = (int) (value >>> bits) - bias;
		long fraction = (value & ((1L << bits) - 1)) << (52 - bits);

		if (to == 4 || to == 8)
		{
			if (exponent < 0 || exponent > bias && fraction != 0)
				return 0;

			if (to == 4 && exponent >= 31)
				return sign == 0 ? 2147483647L : -2147483648L;

			if (exponent >= 63)
				return sign == 0 ? 0x7FFFFFFFFFFFFFFFL : 0x8000000000000000L;

			long integer = fraction | UNIT;
			integer = exponent >= 52 ? integer << (exponent - 52) : integer >>> (52 - exponent);
			return sign == 0 ? integer : -integer;
		}

		if (exponent > bias)
		{
			long infinity = width == 32 ? 0x7F800000L : 0x7FF0000000000000L;
			return fraction == 0 ? sign | infinity : infinity | (1L << (width == 32 ? 22 : 51));
		}

		if (exponent == -bias)
			exponent++;
		else
			fraction |= UNIT;

		return pack(sign, exponent, fraction << 3, width);
	}
}

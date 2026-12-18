/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.real;

/**
 * Exact decimal and hexadecimal input for both floating point formats. The compiler also runs without java.math.
 *
 * @author Konloch
 * @date 12/17/2026
 */
public class Decimal
{
	// Multiplication by sixteen including the carry fits in a signed int.
	private static final int WORD_BITS = 27;
	private static final int WORD_MASK = (1 << WORD_BITS) - 1;
	private static final int MAX_DIGITS = 768;
	private int[] words = new int[4];
	private int length;
	private int digits;
	private int discarded;
	private boolean sticky;

	public void append(int digit)
	{
		append(digit, false);
	}

	public void append(int digit, boolean hex)
	{
		// Keep every binary64 rounding midpoint and track any nonzero tail.
		if (digits >= (hex ? 15 : MAX_DIGITS))
		{
			discarded += hex ? 4 : 1;

			if (digit != 0)
				sticky = true;

			return;
		}

		multiply(hex ? 16 : 10, digit);

		if (length != 0)
			digits++;
	}

	public boolean isZero()
	{
		return length == 0;
	}

	static long build(long mant, int exp, boolean single)
	{
		Decimal number = new Decimal();
		while (mant != 0L)
		{
			number.words[number.length++] = (int) mant & WORD_MASK;
			mant >>>= WORD_BITS;
		}

		return number.bits(exp, single);
	}

	public static long infinity(boolean single)
	{
		return single ? (long) EmulReal.FLT_POS_INF : EmulReal.DBL_POS_INF;
	}

	public long bits(int exp, boolean single)
	{
		return bits(exp, single, false);
	}

	public long bits(int exp, boolean single, boolean hex)
	{
		if (length == 0)
			return 0L;

		int shift = single ? 23 : 52;
		int bias = single ? 127 : 1023;
		exp += discarded;

		Decimal divisor = new Decimal();
		divisor.append(1);

		if (!hex)
		{
			if (exp > 308)
				return infinity(single);

			if (exp < -324 - MAX_DIGITS)
				return 0L;

			// Keep the power of two in the exponent and the power of five in an exact fraction.
			Decimal factor = exp < 0 ? divisor : this;
			int power = exp < 0 ? -exp : exp;
			for (int i = 0; i < power; i++)
				factor.multiply(5, 0);
		}

		// Normalize to [1, 2) before extracting the significand.
		while (compare(divisor) >= 0)
		{
			divisor.multiply(2, 0);
			exp++;
		}

		while (compare(divisor) < 0)
		{
			multiply(2, 0);
			exp--;
		}

		if (exp > bias)
			return infinity(single);

		int count = shift + 1;

		if (exp < 1 - bias)
		{
			count -= 1 - bias - exp;
			exp = 1 - bias;
		}

		if (count < 0)
			return 0L;

		long result = 0L;
		for (int i = 0; i < count; i++)
		{
			result <<= 1;

			if (compare(divisor) >= 0)
			{
				result++;
				subtract(divisor);
			}

			multiply(2, 0);
		}

		// The last doubling compares the remainder with half a unit. Round ties to even.
		int comparison = compare(divisor);

		if (comparison > 0 || comparison == 0 && (sticky || (result & 1L) != 0L))
			result++;

		return ((long) (exp + bias - 1) << shift) + result;
	}

	private void multiply(int factor, int carry)
	{
		for (int i = 0; i < length; i++)
		{
			int value = words[i] * factor + carry;
			words[i] = value & WORD_MASK;
			carry = value >>> WORD_BITS;
		}

		if (carry == 0)
			return;

		if (length == words.length)
		{
			int[] extended = new int[length * 2];
			for (int i = 0; i < length; i++)
				extended[i] = words[i];

			words = extended;
		}

		words[length++] = carry;
	}

	private int compare(Decimal other)
	{
		if (length != other.length)
			return length - other.length;

		for (int i = length - 1; i >= 0; i--)
			if (words[i] != other.words[i])
				return words[i] - other.words[i];

		return 0;
	}

	private void subtract(Decimal other)
	{
		int borrow = 0;
		for (int i = 0; i < length; i++)
		{
			int value = words[i] - borrow;

			if (i < other.length)
				value -= other.words[i];

			words[i] = value & WORD_MASK;
			borrow = value >>> 31;
		}

		while (length > 0 && words[length - 1] == 0)
			length--;
	}
}

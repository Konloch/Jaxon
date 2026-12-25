package java.lang;

/**
 * @author Konloch
 * @author S. Frenz
 * @since 7/21/2024
 */
class X86Math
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

		boolean reduce = magnitude > 0x3FE921FB54442D18L;
		boolean reciprocal = false;
		int control = 0;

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

			// Keep the reduced angle in extended precision until after FPTAN.
			double scale = PAIR_SCALE;
			double half = roundUp != (bits < 0) ? -PAIR_SCALE * 0.5 : PAIR_SCALE * 0.5;
			reciprocal = (quadrant & 1) != 0;

			// Preserve the caller's precision setting and select the 64-bit significand.
			MAGIC.inline(0xD9, 0x7D);
			MAGIC.inlineOffset(1, control, 2); //fnstcw
			MAGIC.inline(0xD9, 0x7D);
			MAGIC.inlineOffset(1, control); //fnstcw
			MAGIC.inline(0x80, 0x4D);
			MAGIC.inlineOffset(1, control, 1);
			MAGIC.inline(0x03); //or precision bits
			MAGIC.inline(0xD9, 0x6D);
			MAGIC.inlineOffset(1, control); //fldcw

			MAGIC.inline(0xDF, 0xAD);
			MAGIC.inlineOffset(4, low); //fild low
			MAGIC.inline(0xDC, 0x8D);
			MAGIC.inlineOffset(4, scale); //fmul scale
			MAGIC.inline(0xDF, 0xAD);
			MAGIC.inlineOffset(4, middle); //fild middle
			MAGIC.inline(0xDE, 0xC1); //faddp
			MAGIC.inline(0xDC, 0x8D);
			MAGIC.inlineOffset(4, scale); //fmul scale
			MAGIC.inline(0xDF, 0xAD);
			MAGIC.inlineOffset(4, high); //fild high
			MAGIC.inline(0xDE, 0xC1); //faddp
			MAGIC.inline(0xDC, 0x8D);
			MAGIC.inlineOffset(4, half); //fmul signed half scale
			MAGIC.inline(0xD9, 0xEB); //fldpi
			MAGIC.inline(0xDE, 0xC9); //fmulp
		}
		else
		{
			MAGIC.inline(0xDD, 0x45);
			MAGIC.inlineOffset(1, nr); //fld nr
		}

		MAGIC.inline(0xD9, 0xF2); //fptan puts 1.0 above the tangent

		if (reciprocal)
		{
			MAGIC.inline(0xDE, 0xF1); //fdivrp
			MAGIC.inline(0xD9, 0xE0); //fchs
		}
		else
			MAGIC.inline(0xDD, 0xD8); //fstp st(0)

		MAGIC.inline(0xDD, 0x5D);
		MAGIC.inlineOffset(1, nr); //fstp nr

		if (reduce)
		{
			MAGIC.inline(0xD9, 0x6D);
			MAGIC.inlineOffset(1, control, 2); //fldcw
		}

		return nr;
	}
	
	static double sqrt(double nr)
	{
		MAGIC.inline(0xDD, 0x45);
		MAGIC.inlineOffset(1, nr); //fld qword [ebp+8]
		MAGIC.inline(0xD9, 0xFA);       //fsqrt
		MAGIC.inline(0xDD, 0x5D);
		MAGIC.inlineOffset(1, nr); //fstp qword [ebp+8]
		return nr;
	}
	
	static double exp(double nr)
	{
		int dummy = 0; //holds FPU state
		MAGIC.ignore(dummy);
		MAGIC.inline(0xD9, 0x7D);
		MAGIC.inlineOffset(1, dummy, 2); //fnstcw word [ebp-2]
		MAGIC.inline(0xD9, 0x7D);
		MAGIC.inlineOffset(1, dummy, 0); //fnstcw word [ebp-4]
		MAGIC.inline(0x80, 0x4D);
		MAGIC.inlineOffset(1, dummy, 1);
		MAGIC.inline(0x0B); //or byte [ebp-3],0x0B
		MAGIC.inline(0xD9, 0x6D);
		MAGIC.inlineOffset(1, dummy); //fldcw word [ebp-4]
		MAGIC.inline(0xDD, 0x45);
		MAGIC.inlineOffset(1, nr); //fld qword [ebp+8]
		MAGIC.inline(0xD9, 0xEA);             //fldl2e
		MAGIC.inline(0xDE, 0xC9);             //fmulp st(1),st
		MAGIC.inline(0xD9, 0xC0);             //fld st(0)
		MAGIC.inline(0xD9, 0xFC);             //frndint
		MAGIC.inline(0xD9, 0xC9);             //fxch st(1)
		MAGIC.inline(0xD8, 0xE1);             //fsub st,st(1)
		MAGIC.inline(0xD9, 0xF0);             //f2xm1
		MAGIC.inline(0xD9, 0xE8);             //fld1
		MAGIC.inline(0xDE, 0xC1);             //faddp st(1),st
		MAGIC.inline(0xD9, 0xC9);             //fxch st(1)
		MAGIC.inline(0xD9, 0xE8);             //fld1
		MAGIC.inline(0xD9, 0xFD);             //fscale
		MAGIC.inline(0xDD, 0xD9);             //fstp st(1)
		MAGIC.inline(0xDE, 0xC9);             //fmulp st(1),st
		MAGIC.inline(0xD9, 0x6D);
		MAGIC.inlineOffset(1, dummy, 2); //fldcw word [ebp-2]
		MAGIC.inline(0xDD, 0x5D);
		MAGIC.inlineOffset(1, nr); //fstp qword [ebp+8]
		return nr;
	}
	
	static double ln(double nr)
	{
		MAGIC.inline(0xD9, 0xE8);       //fld1
		MAGIC.inline(0xDD, 0x45);
		MAGIC.inlineOffset(1, nr); //fld qword [ebp+8]
		MAGIC.inline(0xD9, 0xF1);       //fyl2x
		MAGIC.inline(0xD9, 0xEA);       //fldl2e
		MAGIC.inline(0xDE, 0xF9);       //fdivp
		MAGIC.inline(0xDD, 0x5D);
		MAGIC.inlineOffset(1, nr); //fstp qword [ebp+8]
		return nr;
	}
	
	static double abs(double nr)
	{
		MAGIC.inline(0xDD, 0x45);
		MAGIC.inlineOffset(1, nr); //fld qword [ebp+8]
		MAGIC.inline(0xD9, 0xE1);       //fabs
		MAGIC.inline(0xDD, 0x5D);
		MAGIC.inlineOffset(1, nr); //fstp qword [ebp+8]
		return nr;
	}
}

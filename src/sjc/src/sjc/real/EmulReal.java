/* Copyright (C) 2007, 2008, 2009 Stefan Frenz
 *
 * This file is part of SJC, the Small Java Compiler written by Stefan Frenz.
 *
 * SJC is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SJC is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with SJC. If not, see <http://www.gnu.org/licenses/>.
 */

package sjc.real;

/**
 * EmulReal: handle floating point numbers with integer operations
 *
 * @author S. Frenz
 * @version 091005 removed unneeded methods
 * version 090207 added copyright notice
 * version 080712 removed unneccessary type conversion
 * version 080206 fixed bug in buildFloat and buildDouble with mant==0
 * version 070824 fixed bug in buildFloatFromDouble
 * version 070817 added getLongOf*
 * version 070812 added compareConst*
 * version 070808 initial version
 */

public class EmulReal extends Real
{
	public static final int FLT_POS_ZERO = 0x00000000;
	public static final int FLT_NEG_ZERO = 0x80000000;
	public static final int FLT_POS_INF = 0x7F800000;
	public static final int FLT_NEG_INF = 0xFF800000;
	public static final int FLT_NAN = 0x7FC00000;
	
	private static final int FLT_SIGN_BIT = 0x80000000;
	private static final int FLT_EXP_MASK = 0x7F800000;
	private static final int FLT_MANT_MASK = 0x007FFFFF;
	private static final int FLT_IMPL_ONE = 0x00800000;
	private static final int FLT_EXP_SHIFT = 23;
	private static final int FLT_EXP_BIAS = 150;
	
	public static final long DBL_POS_ZERO = 0x0000000000000000L;
	public static final long DBL_NEG_ZERO = 0x8000000000000000L;
	public static final long DBL_POS_INF = 0x7FF0000000000000L;
	public static final long DBL_NEG_INF = 0xFFF0000000000000L;
	public static final long DBL_NAN = 0x7FF8000000000000L;
	
	private static final long DBL_SIGN_BIT = 0x8000000000000000L;
	private static final long DBL_EXP_MASK = 0x7FF0000000000000L;
	private static final long DBL_MANT_MASK = 0x000FFFFFFFFFFFFFL;
	private static final long DBL_IMPL_ONE = 0x0010000000000000L;
	private static final int DBL_EXP_SHIFT = 52;
	private static final int DBL_EXP_BIAS = 1075;
	
	// ### --- ### float library ### --- ###
	
	public int buildFloat(long mant, int base10exp)
	{
		boolean negative = mant < 0L;

		if (negative)
			mant = -mant;

		int result;

		if (base10exp == 0)
			result = (int) buildBinary(mant, 0, FLT_EXP_SHIFT, FLT_EXP_BIAS);
		else
			result = (int) Decimal.build(mant, base10exp, true);

		return negative ? result | FLT_SIGN_BIT : result;
	}

	public int buildFloat(boolean negative, int mant, int base2exp)
	{
		int result = (int) buildBinary((long) mant & 0xFFFFFFFFL, base2exp, FLT_EXP_SHIFT, FLT_EXP_BIAS);
		return negative ? result | FLT_SIGN_BIT : result;
	}

	public int binOpFloat(int op1, int op2, int op)
	{
		switch (op)
		{
			case A_MINUS:
				return addFloat(op1, negateFloat(op2));
			case A_PLUS:
				return addFloat(op1, op2);
			case A_MUL:
				return mulFloat(op1, op2);
			case A_DIV:
				return divFloat(op1, op2);
			case A_MOD:
				return modFloat(op1, op2);
		}
		return 0;
	}
	
	public int negateFloat(int op1)
	{
		return op1 ^ FLT_SIGN_BIT;
	}
	
	public boolean isNegativeFloat(int op)
	{
		return op < 0; //sign bits are in same position
	}
	
	public int getExponentFloat(int op)
	{
		return ((op & FLT_EXP_MASK) >> FLT_EXP_SHIFT) - FLT_EXP_BIAS;
	}
	
	public int getMantissaFloat(int op)
	{
		return (op & FLT_EXP_MASK) == 0 ? (op & FLT_MANT_MASK) << 1 : (op & FLT_MANT_MASK) | FLT_IMPL_ONE;
	}
	
	public boolean isNaNFloat(int op)
	{
		return (op & ~FLT_SIGN_BIT) > FLT_POS_INF;
	}
	
	public boolean isInfiniteFloat(int op)
	{
		return (op & ~FLT_SIGN_BIT) == FLT_POS_INF;
	}
	
	public boolean isZeroFloat(int op)
	{
		return (op & ~FLT_SIGN_BIT) == 0;
	}
	
	public int addFloat(int op1, int op2)
	{
		boolean inf1, inf2, neg1, neg2, zero1, zero2;
		int exp1, exp2, expDiff, mant1, mant2, tmp;
		
		//check special cases NaN and infinite and zero, extract components of operands
		if (isNaNFloat(op1) || isNaNFloat(op2))
			return FLT_NAN;
		neg1 = isNegativeFloat(op1);
		neg2 = isNegativeFloat(op2);
		if ((inf1 = isInfiniteFloat(op1)) | (inf2 = isInfiniteFloat(op2)))
		{ //at least one op is infinite
			if (inf1 && inf2)
			{ //both infinite
				if (neg1 == neg2)
					return op1; //both have same sign
				return FLT_NAN; //different signs -> result is NaN
			}
			if (inf1)
				return op1; //infinite+finite
			return op2; //finite+infinite
		}
		if ((zero1 = isZeroFloat(op1)) | (zero2 = isZeroFloat(op2)))
		{ //at least one op is zero
			if (zero1 && zero2)
			{ //both zero
				if (neg1 == neg2)
					return op1; //keep sign if same zero-values
				return FLT_POS_ZERO; //positive zero as result of addition of different zero-values
			}
			if (zero1)
				return op2; //zero+nonzero
			return op1; //nonzero+zero
		}
		mant1 = getMantissaFloat(op1) << 5;
		mant2 = getMantissaFloat(op2) << 5;
		exp1 = getExponentFloat(op1) - 5;
		exp2 = getExponentFloat(op2) - 5;
		
		//equalize exponents, result in exp1
		if ((expDiff = exp1 - exp2) < 0)
		{ //exp1<exp2
			mant1 = (int) shiftSticky(mant1, -expDiff);
			exp1 = exp2;
		}
		else if (expDiff > 0)
			mant2 = (int) shiftSticky(mant2, expDiff); //exp1>exp2
		
		//get resulting sign in neg1, if signs different negate smaller mantissa
		if (neg1 ^ neg2)
		{ //signs different
			if (mant1 > mant2)
				mant2 = -mant2; //negate mant2, keep neg1
			else
			{ //negate mant1, invert neg1
				mant1 = -mant1;
				neg1 = !neg1;
			}
		}
		
		//do the real add operation and set up the new value
		mant1 += mant2;
		if ((tmp = buildFloat(neg1, mant1, exp1)) == FLT_NEG_ZERO)
			return FLT_POS_ZERO; //make zero positive
		return tmp;
	}
	
	public int mulFloat(int op1, int op2)
	{
		boolean neg;
		int exp;
		long mant;
		
		//check special cases NaN and infinite
		if (isNaNFloat(op1) || isNaNFloat(op2))
			return FLT_NAN;
		neg = isNegativeFloat(op1) ^ isNegativeFloat(op2);
		if (isInfiniteFloat(op1) || isInfiniteFloat(op2))
		{
			if (isZeroFloat(op1) || isZeroFloat(op2))
				return FLT_NAN;
			return neg ? FLT_NEG_INF : FLT_POS_INF;
		}
		
		//do the real mul operation and set up the new value by multiplying to 24*24=48<64 bit
		exp = getExponentFloat(op1) + getExponentFloat(op2);
		mant = (long) getMantissaFloat(op1) * (long) getMantissaFloat(op2);
		int result = (int) buildBinary(mant, exp, FLT_EXP_SHIFT, FLT_EXP_BIAS);
		return neg ? result | FLT_SIGN_BIT : result;
	}
	
	public int divFloat(int op1, int op2)
	{
		boolean neg, inf1, inf2, zero1, zero2;
		int exp, bits;
		long mant;
		
		//check special cases NaN and infinite and zero
		if (isNaNFloat(op1) || isNaNFloat(op2))
			return FLT_NAN;
		neg = isNegativeFloat(op1) ^ isNegativeFloat(op2);
		if ((inf1 = isInfiniteFloat(op1)) | (inf2 = isInfiniteFloat(op2)))
		{ //at least one op is infinite
			if (inf1 && inf2)
				return FLT_NAN; //both infinite
			if (inf1)
				return neg ? FLT_NEG_INF : FLT_POS_INF; //first operand infinite
			return neg ? FLT_NEG_ZERO : FLT_POS_ZERO; //second operand infinite
		}
		if ((zero1 = isZeroFloat(op1)) | (zero2 = isZeroFloat(op2)))
		{ //at least one op is zero
			if (zero1 && zero2)
				return FLT_NAN; //both zero
			if (zero1)
				return neg ? FLT_NEG_ZERO : FLT_POS_ZERO; //first operand zero
			return neg ? FLT_NEG_INF : FLT_POS_INF; //second operand zero
		}
		
		//do the real div operation and set up the new value
		//shift dividend to the left to increase precision
		mant = getMantissaFloat(op1);
		bits = 63 - bitsUsed(mant); //bits to shift op1 left
		long dividend = mant << bits;
		int divisor = getMantissaFloat(op2);
		mant = dividend / divisor;

		if (dividend % divisor != 0)
			mant |= 1L;

		exp = getExponentFloat(op1) - bits - getExponentFloat(op2);
		int result = (int) buildBinary(mant, exp, FLT_EXP_SHIFT, FLT_EXP_BIAS);
		return neg ? result | FLT_SIGN_BIT : result;
	}
	
	protected int modFloat(int op1, int op2)
	{
		if (isNaNFloat(op1) || isNaNFloat(op2) || isInfiniteFloat(op1) || isZeroFloat(op2))
			return FLT_NAN;

		if ((op1 & ~FLT_SIGN_BIT) < (op2 & ~FLT_SIGN_BIT))
			return op1;

		int exp = getExponentFloat(op2);
		long mant = remainder(getMantissaFloat(op1), getMantissaFloat(op2), getExponentFloat(op1) - exp);
		return buildFloat(isNegativeFloat(op1), (int) mant, exp);
	}

	public int compareConstFloat(int le, int ri, int op)
	{
		switch (op)
		{
			case C_LW:
				if (isNaNFloat(le) || isNaNFloat(ri))
					return 0;
				if (le == FLT_NEG_ZERO)
					le = FLT_POS_ZERO;
				if (ri == FLT_NEG_ZERO)
					ri = FLT_POS_ZERO;
				return (compareHelperFloat(le, ri) < 0) ? 1 : 0;
			case C_LE:
				if (isNaNFloat(le) || isNaNFloat(ri))
					return 0;
				if (le == FLT_NEG_ZERO)
					le = FLT_POS_ZERO;
				if (ri == FLT_NEG_ZERO)
					ri = FLT_POS_ZERO;
				return (compareHelperFloat(le, ri) <= 0) ? 1 : 0;
			case C_EQ:
				return ((le == ri && !isNaNFloat(le)) || (isZeroFloat(le) && isZeroFloat(ri))) ? 1 : 0;
			case C_GE:
				if (isNaNFloat(le) || isNaNFloat(ri))
					return 0;
				if (le == FLT_NEG_ZERO)
					le = FLT_POS_ZERO;
				if (ri == FLT_NEG_ZERO)
					ri = FLT_POS_ZERO;
				return (compareHelperFloat(le, ri) >= 0) ? 1 : 0;
			case C_GT:
				if (isNaNFloat(le) || isNaNFloat(ri))
					return 0;
				if (le == FLT_NEG_ZERO)
					le = FLT_POS_ZERO;
				if (ri == FLT_NEG_ZERO)
					ri = FLT_POS_ZERO;
				return (compareHelperFloat(le, ri) > 0) ? 1 : 0;
			case C_NE:
				return ((le == ri && !isNaNFloat(le)) || (isZeroFloat(le) && isZeroFloat(ri))) ? 0 : 1;
		}
		return 0;
	}
	
	public long getLongOfFloat(int number)
	{
		boolean negative;
		int exp;
		long mant;
		
		if (isNaNFloat(number))
			return 0l;
		negative = isNegativeFloat(number);
		exp = getExponentFloat(number);
		mant = getMantissaFloat(number);
		if (exp > 0)
		{
			if (exp >= 63 || (mant >> (63 - exp) != 0l))
				return negative ? 0x8000000000000000l : 0x7FFFFFFFFFFFFFFFl;
			mant = mant << exp;
		}
		else if (exp < 0)
		{
			if (exp < -24)
				return 0l;
			mant = mant >> -exp;
		}
		return negative ? -mant : mant;
	}
	
	// ### --- ### double library ### --- ###
	
	public long buildDouble(long mant, int base10exp)
	{
		boolean negative = mant < 0L;

		if (negative)
			mant = -mant;

		long result;

		if (base10exp == 0)
			result = buildBinary(mant, 0, DBL_EXP_SHIFT, DBL_EXP_BIAS);
		else
			result = Decimal.build(mant, base10exp, false);

		return negative ? result | DBL_SIGN_BIT : result;
	}

	public long buildDouble(boolean negative, long mant, int base2exp)
	{
		long result = buildBinary(mant, base2exp, DBL_EXP_SHIFT, DBL_EXP_BIAS);
		return negative ? result | DBL_SIGN_BIT : result;
	}

	public long binOpDouble(long op1, long op2, int op)
	{
		switch (op)
		{
			case A_MINUS:
				return addDouble(op1, negateDouble(op2));
			case A_PLUS:
				return addDouble(op1, op2);
			case A_MUL:
				return mulDouble(op1, op2);
			case A_DIV:
				return divDouble(op1, op2);
			case A_MOD:
				return modDouble(op1, op2);
		}
		return 0l;
	}
	
	public long negateDouble(long op)
	{
		return op ^ DBL_SIGN_BIT;
	}
	
	public boolean isNegativeDouble(long op)
	{
		return op < 0l; //sign bits are in same position
	}
	
	public int getExponentDouble(long op)
	{
		return ((int) ((op & DBL_EXP_MASK) >> DBL_EXP_SHIFT)) - DBL_EXP_BIAS;
	}
	
	public long getMantissaDouble(long op)
	{
		return (op & DBL_EXP_MASK) == 0l ? (op & DBL_MANT_MASK) << 1 : (op & DBL_MANT_MASK) | DBL_IMPL_ONE;
	}
	
	public boolean isNaNDouble(long op)
	{
		return (op & ~DBL_SIGN_BIT) > DBL_POS_INF;
	}
	
	public boolean isInfiniteDouble(long op)
	{
		return (op & ~DBL_SIGN_BIT) == DBL_POS_INF;
	}
	
	public boolean isZeroDouble(long op)
	{
		return (op & ~DBL_SIGN_BIT) == 0l;
	}
	
	public long addDouble(long op1, long op2)
	{
		boolean inf1, inf2, neg1, neg2, zero1, zero2;
		int exp1, exp2, expDiff;
		long mant1, mant2, tmp;
		
		//check special cases NaN and infinite and zero, extract components of operands
		if (isNaNDouble(op1) || isNaNDouble(op2))
			return DBL_NAN;
		neg1 = isNegativeDouble(op1);
		neg2 = isNegativeDouble(op2);
		if ((inf1 = isInfiniteDouble(op1)) | (inf2 = isInfiniteDouble(op2)))
		{ //at least one op is infinite
			if (inf1 && inf2)
			{ //both infinite
				if (neg1 == neg2)
					return op1; //both have same sign
				return DBL_NAN; //different signs -> result is NaN
			}
			if (inf1)
				return op1; //infinite+finite
			return op2; //finite+infinite
		}
		if ((zero1 = isZeroDouble(op1)) | (zero2 = isZeroDouble(op2)))
		{ //at least one op is zero
			if (zero1 && zero2)
			{ //both zero
				if (neg1 == neg2)
					return op1; //keep sign if same zero-values
				return DBL_POS_ZERO; //positive zero as result of addition of different zero-values
			}
			if (zero1)
				return op2; //zero+nonzero
			return op1; //nonzero+zero
		}
		mant1 = getMantissaDouble(op1) << 5;
		mant2 = getMantissaDouble(op2) << 5;
		exp1 = getExponentDouble(op1) - 5;
		exp2 = getExponentDouble(op2) - 5;
		
		//equalize exponents, result in exp1
		if ((expDiff = exp1 - exp2) < 0)
		{ //exp1<exp2
			mant1 = shiftSticky(mant1, -expDiff);
			exp1 = exp2;
		}
		else if (expDiff > 0)
			mant2 = shiftSticky(mant2, expDiff); //exp1>exp2
		
		//get resulting sign in neg1, if signs different negate smaller mantissa
		if (neg1 ^ neg2)
		{ //signs different
			if (mant1 > mant2)
				mant2 = -mant2; //negate mant2, keep neg1
			else
			{ //negate mant1, invert neg1
				mant1 = -mant1;
				neg1 = !neg1;
			}
		}
		
		//do the real add operation and set up the new value
		mant1 += mant2;
		
		if ((tmp = buildDouble(neg1, mant1, exp1)) == DBL_NEG_ZERO)
			return DBL_POS_ZERO; //make zero positive
		return tmp;
	}
	
	public long mulDouble(long op1, long op2)
	{
		boolean neg;
		int exp, bits;
		long mant1, mant2, m1lo, m1hi, m2lo, m2hi, tmp1, tmp2, tmp3;
		
		//check special cases NaN and infinite
		if (isNaNDouble(op1) || isNaNDouble(op2))
			return DBL_NAN;
		neg = isNegativeDouble(op1) ^ isNegativeDouble(op2);
		if (isInfiniteDouble(op1) || isInfiniteDouble(op2))
		{
			if (isZeroDouble(op1) || isZeroDouble(op2))
				return DBL_NAN;
			return neg ? DBL_NEG_INF : DBL_POS_INF;
		}
		
		//do the real mul operation and set up the new value by multiplying to 53*53=106<128 bit
		exp = getExponentDouble(op1) + getExponentDouble(op2);
		mant1 = getMantissaDouble(op1);
		mant2 = getMantissaDouble(op2);
		m1lo = mant1 & 0x1FFFFFFFl; //29 of 64 bits used
		m1hi = mant1 >>> 29;       //24 of 64 bits used
		m2lo = mant2 & 0x1FFFFFFFl; //29 of 64 bits used
		m2hi = mant2 >>> 29;       //24 of 64 bits used
		tmp1 = m1lo * m2lo;           //maximum of 58 bits used
		tmp2 = m1lo * m2hi + m1hi * m2lo; //maximum of 54 bits used
		tmp3 = m1hi * m2hi;           //maximum of 48 bits used
		tmp1 += (tmp2 & 0x1FFFFFFFl) << 29; //add upper part of tmp2 to tmp1
		tmp3 += (tmp2 >>> 29) + (tmp1 >>> 58); //add lower part of tmp2 to tmp3, respect carry of tmp1/2-add
		if (tmp3 == 0l)
			return buildDouble(neg, tmp1, exp); //upper bits stored in tmp3 all zero

		bits = bitsUsed(tmp3);
		long mant = shiftSticky(tmp1 & 0x03FFFFFFFFFFFFFFL, bits) | (tmp3 << (58 - bits));
		return buildDouble(neg, mant, exp + bits);
	}
	
	public long divDouble(long op1, long op2)
	{
		boolean neg, inf1, inf2, zero1, zero2;
		int exp, bits1, bits2;
		long mant1, mant2, mant = 0l;
		
		//check special cases NaN and infinite and zero
		if (isNaNDouble(op1) || isNaNDouble(op2))
			return DBL_NAN;
		neg = isNegativeDouble(op1) ^ isNegativeDouble(op2);
		if ((inf1 = isInfiniteDouble(op1)) | (inf2 = isInfiniteDouble(op2)))
		{ //at least one op is infinite
			if (inf1 && inf2)
				return DBL_NAN; //both infinite
			if (inf1)
				return neg ? DBL_NEG_INF : DBL_POS_INF; //first operand infinite
			return neg ? DBL_NEG_ZERO : DBL_POS_ZERO; //second operand infinite
		}
		if ((zero1 = isZeroDouble(op1)) | (zero2 = isZeroDouble(op2)))
		{ //at least one op is zero
			if (zero1 && zero2)
				return DBL_NAN; //both zero
			if (zero1)
				return neg ? DBL_NEG_ZERO : DBL_POS_ZERO; //first operand zero
			return neg ? DBL_NEG_INF : DBL_POS_INF; //second operand zero
		}
		
		//do the real div operation and set up the new value, unfortunately long precision is not enough
		//therefore do slow shift/div/mod/sub-divide
		mant1 = getMantissaDouble(op1);
		mant2 = getMantissaDouble(op2);
		exp = getExponentDouble(op1) - getExponentDouble(op2);
		while (true)
		{
			bits1 = 63 - bitsUsed(mant1);
			bits2 = 64 - bitsUsed(mant);
			if (bits2 < bits1)
				bits1 = bits2;
			if (bits1 <= 8)
				break;
			mant1 = mant1 << bits1;
			mant = mant << bits1;
			exp -= bits1;
			mant |= mant1 / mant2;
			mant1 %= mant2;
		}

		if (mant1 != 0L)
			mant |= 1L;

		return buildDouble(neg, mant, exp);
	}
	
	protected long modDouble(long op1, long op2)
	{
		if (isNaNDouble(op1) || isNaNDouble(op2) || isInfiniteDouble(op1) || isZeroDouble(op2))
			return DBL_NAN;

		if ((op1 & ~DBL_SIGN_BIT) < (op2 & ~DBL_SIGN_BIT))
			return op1;

		int exp = getExponentDouble(op2);
		long mant = remainder(getMantissaDouble(op1), getMantissaDouble(op2), getExponentDouble(op1) - exp);
		return buildDouble(isNegativeDouble(op1), mant, exp);
	}

	private static long remainder(long value, long divisor, int shift)
	{
		// A reduced significand has at most 53 bits. Keep each shift within a positive long.
		value %= divisor;
		while (shift > 0 && value != 0)
		{
			int bits = shift > 10 ? 10 : shift;
			value = (value << bits) % divisor;
			shift -= bits;
		}

		return value;
	}

	public int compareConstDouble(long le, long ri, int op)
	{
		switch (op)
		{
			case C_LW:
				if (isNaNDouble(le) || isNaNDouble(ri))
					return 0;
				if (le == DBL_NEG_ZERO)
					le = DBL_POS_ZERO;
				if (ri == DBL_NEG_ZERO)
					ri = DBL_POS_ZERO;
				return (compareHelperDouble(le, ri) < 0) ? 1 : 0;
			case C_LE:
				if (isNaNDouble(le) || isNaNDouble(ri))
					return 0;
				if (le == DBL_NEG_ZERO)
					le = DBL_POS_ZERO;
				if (ri == DBL_NEG_ZERO)
					ri = DBL_POS_ZERO;
				return (compareHelperDouble(le, ri) <= 0) ? 1 : 0;
			case C_EQ:
				return ((le == ri && !isNaNDouble(le)) || (isZeroDouble(le) && isZeroDouble(ri))) ? 1 : 0;
			case C_GE:
				if (isNaNDouble(le) || isNaNDouble(ri))
					return 0;
				if (le == DBL_NEG_ZERO)
					le = DBL_POS_ZERO;
				if (ri == DBL_NEG_ZERO)
					ri = DBL_POS_ZERO;
				return (compareHelperDouble(le, ri) >= 0) ? 1 : 0;
			case C_GT:
				if (isNaNDouble(le) || isNaNDouble(ri))
					return 0;
				if (le == DBL_NEG_ZERO)
					le = DBL_POS_ZERO;
				if (ri == DBL_NEG_ZERO)
					ri = DBL_POS_ZERO;
				return (compareHelperDouble(le, ri) > 0) ? 1 : 0;
			case C_NE:
				return ((le == ri && !isNaNDouble(le)) || (isZeroDouble(le) && isZeroDouble(ri))) ? 0 : 1;
		}
		return 0;
	}
	
	public long getLongOfDouble(long number)
	{
		boolean negative;
		int exp;
		long mant;
		
		if (isNaNDouble(number))
			return 0l;
		negative = isNegativeDouble(number);
		exp = getExponentDouble(number);
		mant = getMantissaDouble(number);
		if (exp > 0)
		{
			if (exp >= 63 || (mant >> (63 - exp) != 0l))
				return negative ? 0x8000000000000000l : 0x7FFFFFFFFFFFFFFFl;
			mant = mant << exp;
		}
		else if (exp < 0)
		{
			if (exp < -53)
				return 0l;
			mant = mant >> -exp;
		}
		return negative ? -mant : mant;
	}
	
	// ### --- ### conversion between float and double ### --- ###
	
	public int buildFloatFromDouble(long number)
	{
		if (isNaNDouble(number))
			return FLT_NAN;

		if (isInfiniteDouble(number))
			return isNegativeDouble(number) ? FLT_NEG_INF : FLT_POS_INF;

		int result = (int) buildBinary(getMantissaDouble(number), getExponentDouble(number), FLT_EXP_SHIFT, FLT_EXP_BIAS);
		return isNegativeDouble(number) ? result | FLT_SIGN_BIT : result;
	}
	
	public long buildDoubleFromFloat(int number)
	{
		if (isNaNFloat(number))
			return DBL_NAN;

		if (isInfiniteFloat(number))
			return isNegativeFloat(number) ? DBL_NEG_INF : DBL_POS_INF;

		return buildDouble(isNegativeFloat(number), getMantissaFloat(number), getExponentFloat(number));
	}
	
	// ### --- ### little helper ### --- ###
	
	private int compareHelperFloat(int le, int ri)
	{
		if (le < 0)
			return (ri < 0) ? ri - le : -1;
		return (ri < 0) ? 1 : le - ri;
	}
	
	private int compareHelperDouble(long le, long ri)
	{
		if (le == ri)
			return 0;

		if (le < 0L && ri < 0L)
			return le > ri ? -1 : 1;

		return le < ri ? -1 : 1;
	}
	
	private static int bitsUsed(long number)
	{
		if (number == 0l)
			return 0;
		//check upper int, afterwards work on 32 bit
		if ((int) (number >>> 32) == 0)
			return bitsUsed((int) number);
		return bitsUsed((int) (number >>> 32)) + 32;
	}
	
	private static int bitsUsed(int number)
	{
		int used = 32, mask = 0xFFFF0000, bits = 16;
		
		if (number == 0)
			return 0;
		//search highest bit set
		while ((number & 0x80000000) == 0 && bits != 0)
		{
			if ((number & mask) == 0)
			{
				number = number << bits;
				used -= bits;
			}
			bits = bits >>> 1;
			mask = mask << bits;
		}
		//return value
		return used;
	}
	
	private static long buildBinary(long mant, int exp, int fractionBits, int bias)
	{
		if (mant == 0L)
			return 0L;

		// Clamp the exponent before rounding so subnormal results are rounded only once.
		int shift = bitsUsed(mant) - fractionBits - 1;

		if (exp + shift < 1 - bias)
			shift = 1 - bias - exp;

		int exponent = exp + shift + bias;
		int infinity = (bias - fractionBits) * 2 + 1;

		if (exponent >= infinity)
			return (long) infinity << fractionBits;

		long result = shift > 0 ? shiftRounded64(mant, shift) : mant << -shift;

		// The implicit leading bit and any carry from rounding belong in the exponent.
		return ((long) (exponent - 1) << fractionBits) + result;
	}

	private static long shiftRounded64(long number, int shift)
	{
		if (shift > 64)
			return 0L;

		if (shift == 64)
			return number < 0L && number != 0x8000000000000000L ? 1L : 0L;

		long result = number >>> shift;
		long half = 1L << (shift - 1);
		long remainder = number & ((1L << shift) - 1L);

		if (remainder > half || remainder == half && (result & 1L) != 0L)
			result++;

		return result;
	}

	private static long shiftSticky(long number, int shift)
	{
		// Keep discarded bits in the low bit until buildBinary rounds the final result.
		if (shift >= 64)
			return number == 0L ? 0L : 1L;

		long result = number >>> shift;
		return (result << shift) == number ? result : result | 1L;
	}
}

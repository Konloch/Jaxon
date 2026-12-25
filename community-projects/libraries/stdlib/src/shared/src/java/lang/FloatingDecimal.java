package java.lang;

final class FloatingDecimal
{
	private static final int BASE = 1000000000;

	static String toString(float value)
	{
		int bits = Float.floatToRawIntBits(value);
		return convert(bits < 0, bits >>> 23 & 255, bits & 0x7FFFFF, 23, 255);
	}

	static String toString(double value)
	{
		long bits = Double.doubleToRawLongBits(value);
		return convert(bits < 0, (int) (bits >>> 52) & 2047, bits & 0xFFFFFFFFFFFFFL, 52, 2047);
	}

	private static String convert(boolean negative, int encoded, long fraction, int fractionBits, int maxExponent)
	{
		if (encoded == maxExponent)
		{
			if (fraction != 0)
				return "NaN";

			return negative ? "-Infinity" : "Infinity";
		}

		if (encoded == 0 && fraction == 0)
			return negative ? "-0.0" : "0.0";

		long significand = encoded == 0 ? fraction : fraction | 1L << fractionBits;
		int exponent = (encoded == 0 ? 1 : encoded) - (maxExponent >> 1) - fractionBits;

		if (exponent <= 0 && exponent >= -fractionBits && (significand & (1L << -exponent) - 1) == 0)
			return format(negative, significand >> -exponent, 0);

		// In quarter ulps the two rounding boundaries are integers. At a normal
		// power of two above the smallest normal, the lower spacing is halved.
		long center = significand << 2;
		long lower = center - (fraction == 0 && encoded > 1 ? 1 : 2);
		boolean inclusive = (significand & 1) == 0;
		exponent -= 2;

		// For a negative binary exponent, multiply by 5^(-exponent) and move
		// the decimal point. The value and its boundaries share this scale.
		int[] power = new int[2 + (exponent < 0 ? -exponent / 12 : exponent / 29)];
		int length = scale(power, exponent);
		int[] words = new int[length + 2];
		int used = product(power, length, center, words);
		int digits = (used - 1) * 9;
		for (int top = words[used - 1]; top != 0; top /= 10)
			digits++;

		// Keep 18 leading positions and a sticky bit. This preserves every
		// halfway and endpoint decision through the required 17 digits.
		int cut = digits - 18;
		long middle = prefix(words, used, cut);
		used = product(power, length, lower, words);
		long min = prefix(words, used, cut);
		used = product(power, length, center + 2, words);
		long max = prefix(words, used, cut);

		// Java considers one- and two-digit decimals together. At each finer
		// precision, choose the nearest decimal inside the rounding interval.
		int decimalExponent = digits - 2 + (exponent < 0 ? exponent : 0);
		for (long step = 20000000000000000L; ; step /= 10)
		{
			long first = min / step;
			if (min % step != 0 || !inclusive)
				first++;

			long last = max / step;
			if (max % step == 0 && !inclusive)
				last--;

			if (first <= last)
			{
				long nearest = middle / step;
				long remainder = middle % step;
				if (remainder > step / 2 || remainder == step / 2 && (nearest & 1) != 0)
					nearest++;

				if (nearest < first)
					nearest = first;
				else if (nearest > last)
					nearest = last;

				return format(negative, nearest, decimalExponent);
			}

			decimalExponent--;
		}
	}

	private static int scale(int[] power, int exponent)
	{
		power[0] = 1;
		int length = 1;
		while (exponent != 0)
		{
			int factor = 1;
			if (exponent <= -12)
			{
				factor = 244140625;
				exponent += 12;
			}
			else if (exponent < 0)
			{
				while (exponent < 0)
				{
					factor *= 5;
					exponent++;
				}
			}
			else
			{
				int bits = exponent > 29 ? 29 : exponent;
				factor <<= bits;
				exponent -= bits;
			}

			long carry = 0;
			for (int i = 0; i < length; i++)
			{
				long value = (long) power[i] * factor + carry;
				carry = value / BASE;
				power[i] = (int) (value - carry * BASE);
			}

			if (carry != 0)
				power[length++] = (int) carry;
		}

		return length;
	}

	private static int product(int[] power, int length, long multiplier, int[] words)
	{
		long low = multiplier % BASE;
		long high = multiplier / BASE;
		long carry = 0;
		for (int i = 0; i <= length; i++)
		{
			if (i < length)
				carry += low * power[i];
			if (i > 0)
				carry += high * power[i - 1];

			long next = carry / BASE;
			words[i] = (int) (carry - next * BASE);
			carry = next;
		}

		if (carry != 0)
		{
			words[length + 1] = (int) carry;
			return length + 2;
		}

		return words[length] == 0 ? length : length + 1;
	}

	private static long prefix(int[] words, int used, int cut)
	{
		int skip = cut > 0 ? cut / 9 : 0;
		int divisor = 1;
		for (int i = 0; i < cut % 9; i++)
			divisor *= 10;

		long value = 0;
		for (int i = used - 1; i > skip; i--)
			value = value * BASE + words[i];

		value = value * (BASE / divisor) + words[skip] / divisor;
		for (int i = cut; i < 0; i++)
			value *= 10;

		boolean sticky = words[skip] % divisor != 0;
		for (int i = 0; i < skip && !sticky; i++)
			sticky = words[i] != 0;

		return (value << 1) + (sticky ? 1 : 0);
	}

	private static String format(boolean negative, long significand, int scale)
	{
		String digits = String.valueOf(significand);
		int length = digits.length();
		int exponent = length - 1 + scale;
		while (length > 1 && digits.charAt(length - 1) == '0')
			length--;

		boolean scientific = exponent < -3 || exponent >= 7;
		int point = scientific ? 1 : exponent + 1;
		char[] result = new char[25];
		int pos = 0;
		if (negative)
			result[pos++] = '-';

		if (point <= 0)
		{
			result[pos++] = '0';
			result[pos++] = '.';
			for (int i = point; i < 0; i++)
				result[pos++] = '0';
		}

		for (int i = 0; i < length; i++)
		{
			if (point > 0 && i == point)
				result[pos++] = '.';

			result[pos++] = digits.charAt(i);
		}

		if (point >= length)
		{
			for (int i = length; i < point; i++)
				result[pos++] = '0';

			result[pos++] = '.';
			result[pos++] = '0';
		}

		if (scientific)
		{
			result[pos++] = 'E';
			String exp = String.valueOf(exponent);
			exp.getChars(0, exp.length(), result, pos);
			pos += exp.length();
		}

		return new String(result, 0, pos);
	}
}

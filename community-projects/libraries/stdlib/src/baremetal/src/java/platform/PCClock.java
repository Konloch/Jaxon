package java.platform;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class PCClock implements Clock
{
	private static final int FREQUENCY = 3579545;
	private int previous;
	private long seconds, ticks;

	@Override
	public long nanoTime()
	{
		// Use the RTC to recover whole wraps of the 24-bit PM timer between reads.
		long now = currentTimeMillis() / 1000;
		int count = MAGIC.rIOs32(0x608) & 0xFFFFFF;
		int delta = (count - previous) & 0xFFFFFF;

		if (seconds != 0 && now > seconds)
		{
			long missing = (now - seconds) * FREQUENCY - delta;
			if (missing > 0)
				ticks += (missing + 0x800000) & ~0xFFFFFFL;
		}

		ticks += delta;
		seconds = now;
		previous = count;
		return ticks / FREQUENCY * 1000000000L + ticks % FREQUENCY * 1000000000L / FREQUENCY;
	}

	private int read(int register)
	{
		MAGIC.wIOs8(0x70, (byte) register);
		return MAGIC.rIOs8(0x71) & 255;
	}

	private int decode(int value, int mode)
	{
		if ((mode & 4) != 0)
			return value;

		return (value >> 4) * 10 + (value & 15);
	}

	@Override
	public long currentTimeMillis()
	{
		// Read the UTC CMOS clock outside its update window.
		int second, minute, hour, day, month, year, mode;
		do
		{
			while ((read(10) & 128) != 0)
			{
			}

			mode = read(11);
			second = read(0);
			minute = read(2);
			hour = read(4);
			day = read(7);
			month = read(8);
			year = read(9);
		}
		while ((read(10) & 128) != 0 || read(0) != second);

		second = decode(second, mode);
		minute = decode(minute, mode);

		if ((mode & 2) == 0)
			hour = decode(hour & 127, mode) % 12 + ((hour & 128) != 0 ? 12 : 0);
		else
			hour = decode(hour, mode);

		day = decode(day, mode);
		month = decode(month, mode);
		year = decode(year, mode);
		year += year < 70 ? 2000 : 1900;

		// Count days since 1970. Every fourth year in 1970 through 2069 is a leap year.
		int days = (year - 1970) * 365 + (year - 1969) / 4 + day - 1;
		for (int i = 1; i < month; i++)
		{
			if (i == 2)
				days += year % 4 == 0 ? 29 : 28;
			else if (i == 4 || i == 6 || i == 9 || i == 11)
				days += 30;
			else
				days += 31;
		}

		return (((days * 24L + hour) * 60 + minute) * 60 + second) * 1000;
	}
}

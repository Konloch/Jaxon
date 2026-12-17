package java.util;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class Random
{
	private static final long MULTIPLIER = 0x5DEECE66DL;
	private static final long MASK = 0xFFFFFFFFFFFFL;
	private static long sequence;
	private long seed;
	private double gaussian;
	private boolean hasGaussian;

	public Random()
	{
		this(System.nanoTime() ^ ++sequence * MULTIPLIER);
	}

	public Random(long seed)
	{
		setSeed(seed);
	}

	public void setSeed(long seed)
	{
		this.seed = (seed ^ MULTIPLIER) & MASK;
		hasGaussian = false;
	}

	protected int next(int bits)
	{
		seed = (seed * MULTIPLIER + 11L) & MASK;
		return (int) (seed >>> (48 - bits));
	}

	public void nextBytes(byte[] bytes)
	{
		if (bytes == null)
			throw new NullPointerException("Missing byte array");

		int index = 0;
		while (index < bytes.length)
		{
			int value = nextInt();
			for (int i = 0; i < 4 && index < bytes.length; i++)
			{
				bytes[index++] = (byte) value;
				value >>>= 8;
			}
		}
	}

	public int nextInt()
	{
		return next(32);
	}

	public int nextInt(int bound)
	{
		if (bound <= 0)
			throw new IllegalArgumentException("Bound must be positive");

		int mask = bound - 1;
		if ((bound & mask) == 0)
			return (int) ((long) bound * next(31) >>> 31);

		// Reject the incomplete interval at the end of the 31-bit range.
		int bits, value;
		do
		{
			bits = next(31);
			value = bits % bound;
		}
		while (bits - value + mask < 0);

		return value;
	}

	public long nextLong()
	{
		long high = next(32);
		return (high << 32) + next(32);
	}

	public boolean nextBoolean()
	{
		return next(1) != 0;
	}

	public float nextFloat()
	{
		return next(24) / 16777216.0f;
	}

	public double nextDouble()
	{
		long high = next(26);
		return ((high << 27) + next(27)) / 9007199254740992.0;
	}

	public double nextGaussian()
	{
		if (hasGaussian)
		{
			hasGaussian = false;
			return gaussian;
		}

		double x, y, radius;
		do
		{
			x = 2.0 * nextDouble() - 1.0;
			y = 2.0 * nextDouble() - 1.0;
			radius = x * x + y * y;
		}
		while (radius >= 1.0 || radius == 0.0);

		double scale = Math.sqrt(-2.0 * Math.log(radius) / radius);
		gaussian = y * scale;
		hasGaussian = true;
		return x * scale;
	}
}

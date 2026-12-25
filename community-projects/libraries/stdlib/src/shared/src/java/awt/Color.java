package java.awt;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Color
{
	public static final Color BLACK = new Color(0);
	public static final Color WHITE = new Color(0xFFFFFF);
	public static final Color RED = new Color(0xFF0000);
	public static final Color GREEN = new Color(0x00FF00);
	public static final Color BLUE = new Color(0x0000FF);
	public static final Color YELLOW = new Color(0xFFFF00);
	public static final Color CYAN = new Color(0x00FFFF);
	public static final Color MAGENTA = new Color(0xFF00FF);
	public static final Color GRAY = new Color(0x808080);
	public static final Color LIGHT_GRAY = new Color(0xC0C0C0);
	public static final Color DARK_GRAY = new Color(0x404040);
	public static final Color PINK = new Color(0xFFAFAF);
	public static final Color ORANGE = new Color(0xFFC800);

	public static final Color black = BLACK, white = WHITE, red = RED, green = GREEN, blue = BLUE;
	public static final Color yellow = YELLOW, cyan = CYAN, magenta = MAGENTA, pink = PINK, orange = ORANGE;
	public static final Color gray = GRAY, lightGray = LIGHT_GRAY, darkGray = DARK_GRAY;

	private final int value;

	public Color(int rgb)
	{
		value = rgb | 0xFF000000;
	}

	public Color(int red, int green, int blue)
	{
		if (((red | green | blue) & ~255) != 0)
			throw new IllegalArgumentException("Invalid color");

		value = 0xFF000000 | red << 16 | green << 8 | blue;
	}

	public int getRGB()
	{
		return value;
	}

	public int getRed()
	{
		return value >> 16 & 255;
	}

	public int getGreen()
	{
		return value >> 8 & 255;
	}

	public int getBlue()
	{
		return value & 255;
	}

	public int getAlpha()
	{
		return value >>> 24;
	}

	public Color brighter()
	{
		if ((value & 0xFFFFFF) == 0)
			return new Color(3, 3, 3);

		return new Color(brighter(getRed()), brighter(getGreen()), brighter(getBlue()));
	}

	private static int brighter(int channel)
	{
		if (channel == 0)
			return 0;

		return Math.min(255, Math.max(3, channel) * 10 / 7);
	}

	public Color darker()
	{
		return new Color(darker(getRed()), darker(getGreen()), darker(getBlue()));
	}

	private static int darker(int channel)
	{
		// AWT's double multiplication by 0.7 rounds just below an integer for these channels.
		if (channel == 90 || channel == 170 || channel == 180)
			return channel * 7 / 10 - 1;

		return channel * 7 / 10;
	}
}

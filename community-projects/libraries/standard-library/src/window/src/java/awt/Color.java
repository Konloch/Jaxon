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
}

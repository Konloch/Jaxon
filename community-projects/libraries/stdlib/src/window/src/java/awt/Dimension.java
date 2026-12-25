package java.awt;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Dimension
{
	public int width, height;

	public Dimension()
	{
	}

	public Dimension(Dimension size)
	{
		this(size.width, size.height);
	}

	public Dimension(int width, int height)
	{
		this.width = width;
		this.height = height;
	}

	public Dimension getSize()
	{
		return new Dimension(width, height);
	}

	public void setSize(int width, int height)
	{
		this.width = width;
		this.height = height;
	}

	public void setSize(Dimension size)
	{
		setSize(size.width, size.height);
	}
}

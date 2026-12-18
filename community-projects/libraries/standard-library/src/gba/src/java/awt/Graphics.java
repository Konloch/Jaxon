package java.awt;

import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Graphics
{
	private Component component;
	private BufferedImage target, pending;
	private Color color = Color.WHITE;
	private boolean dirty;

	Graphics(Component component)
	{
		this.component = component;
	}

	public Graphics(BufferedImage image)
	{
		if (image == null)
			rte.DynamicRuntime.rtError();

		target = image;
	}

	public Color getColor()
	{
		return color;
	}

	public void setColor(Color color)
	{
		if (color != null)
			this.color = color;
	}

	// Keep full-frame draws zero-copy unless another drawing operation follows.
	private BufferedImage surface()
	{
		if (component == null)
			return target;

		int width = component.getWidth(), height = component.getHeight();

		if (target == null || target.getWidth() != width || target.getHeight() != height)
			target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ABGR);

		if (pending != null)
		{
			copy(pending, target, 0, 0);
			pending = null;
		}

		dirty = true;
		return target;
	}

	public boolean drawImage(Image image, int x, int y, ImageObserver observer)
	{
		if (!(image instanceof BufferedImage))
			return false;

		BufferedImage source = (BufferedImage) image;

		if (component != null && x == 0 && y == 0 && source.getWidth() == component.getWidth() && source.getHeight() == component.getHeight())
		{
			pending = source;
			dirty = true;
		}
		else
			copy(source, surface(), x, y);

		return true;
	}

	private static void copy(BufferedImage source, BufferedImage dest, int x, int y)
	{
		if (x >= dest.getWidth() || y >= dest.getHeight() || x <= -source.getWidth() || y <= -source.getHeight())
			return;

		int left = max(0, x), top = max(0, y);
		int width = min(dest.getWidth() - left, source.getWidth() - (left - x));
		int height = min(dest.getHeight() - top, source.getHeight() - (top - y));

		for (int row = top; row < top + height; row++)
			for (int col = left; col < left + width; col++)
				dest.setRGB(col, row, source.getRGB(col - x, row - y));
	}

	public void fillRect(int x, int y, int width, int height)
	{
		if (width <= 0 || height <= 0 || x <= -width || y <= -height)
			return;

		BufferedImage image = surface();
		int left = max(0, x), top = max(0, y);
		int right = left + min(image.getWidth() - left, width - (left - x));
		int bottom = top + min(image.getHeight() - top, height - (top - y));
		int rgb = color.getRGB();

		for (int row = top; row < bottom; row++)
			for (int col = left; col < right; col++)
				image.setRGB(col, row, rgb);
	}

	public void drawRect(int x, int y, int width, int height)
	{
		if (width < 0 || height < 0)
			return;

		fillRect(x, y, width + 1, 1);
		fillRect(x, y + height, width + 1, 1);
		fillRect(x, y, 1, height + 1);
		fillRect(x + width, y, 1, height + 1);
	}

	private static int max(int a, int b)
	{
		return a > b ? a : b;
	}

	private static int min(int a, int b)
	{
		return a < b ? a : b;
	}

	public void dispose()
	{
		if (component != null && dirty)
		{
			component.showImage(pending == null ? target : pending);
			pending = null;
			dirty = false;
		}
	}
}

package java.awt;

import java.awt.image.BufferedImage;
import java.awt.image.DrawingSurface;
import java.awt.image.ImageObserver;
import java.platform.AwtRenderer;
import java.platform.FrameBuffer;
import java.platform.WindowSystem;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Graphics
{
	private FrameBuffer buffer;
	private DrawingSurface drawing;
	private Component component;
	private BufferedImage target, pending;
	private int stride, rows;
	private Color color = Color.WHITE;
	private boolean dirty;

	Graphics(int width, int height)
	{
		resize(width, height);
	}

	void resize(int width, int height)
	{
		// Consoles can supply a native panel buffer instead of an integer image.
		if (component == null && WindowSystem.IMAGE_TYPE == BufferedImage.TYPE_INT_ARGB)
		{
			if (stride != width || rows != height || buffer == null)
				buffer = AwtRenderer.allocate(width, height);
			else
				buffer.fillRect(0, 0, width, height, 0);
		}
		else
		{
			int type = component == null ? BufferedImage.TYPE_INT_ARGB : WindowSystem.IMAGE_TYPE;
			drawing = DrawingSurface.resize(drawing, width, height, type);
			target = drawing.image;
			buffer = AwtRenderer.wrap(drawing, buffer);
		}

		stride = width;
		rows = height;
	}

	void present(Canvas canvas)
	{
		buffer.present(canvas);
	}

	Graphics(Component component)
	{
		this.component = component;
	}

	public Graphics(BufferedImage image)
	{
		if (image == null)
			throw new NullPointerException("Missing image");

		setTarget(image);
	}

	private void setTarget(BufferedImage image)
	{
		target = image;
		buffer = FrameBuffer.wrap(image);
		stride = image.getWidth();
		rows = image.getHeight();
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
	private void surface()
	{
		if (component == null)
		{
			if (target != null && target.getRaster().isResizable())
			{
				stride = target.getWidth();
				rows = target.getHeight();
			}

			return;
		}

		int width = component.getWidth(), height = component.getHeight();

		if (target == null || stride != width || rows != height)
			resize(width, height);

		if (pending != null)
		{
			copy(pending, 0, 0);
			pending = null;
		}

		dirty = true;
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
		{
			surface();
			copy(source, x, y);
		}

		return true;
	}

	private void copy(BufferedImage source, int x, int y)
	{
		if (x >= stride || y >= rows || x <= -source.getWidth() || y <= -source.getHeight())
			return;

		if (AwtRenderer.image(buffer, source, x, y))
			return;

		AwtRenderer.pixels(buffer);

		int left = Math.max(0, x), top = Math.max(0, y);
		int width = Math.min(stride - left, source.getWidth() - (left - x));
		int height = Math.min(rows - top, source.getHeight() - (top - y));

		for (int row = top; row < top + height; row++)
			for (int col = left; col < left + width; col++)
				buffer.setRGB(col, row, source.getRGB(col - x, row - y));
	}

	public void fillRect(int x, int y, int width, int height)
	{
		fillRect(x, y, width, height, color.getRGB());
	}

	public void clearRect(int x, int y, int width, int height)
	{
		fillRect(x, y, width, height, Color.BLACK.getRGB());
	}

	private void fillRect(int x, int y, int width, int height, int rgb)
	{
		if (width <= 0 || height <= 0 || x <= -width || y <= -height)
			return;

		if (component != null)
			surface();

		buffer.fillRect(x, y, width, height, rgb);
	}

	public void drawString(String text, int x, int baseline)
	{
		BitmapFont.draw(this, text, x, baseline, 1);
	}

	public void drawString(String text, int x, int baseline, int scale)
	{
		BitmapFont.draw(this, text, x, baseline, scale);
	}

	public void drawLine(int x1, int y1, int x2, int y2)
	{
		surface();
		long dx = (long) x2 - x1, dy = (long) y2 - y1;
		boolean steep = (dy < 0 ? -dy : dy) > (dx < 0 ? -dx : dx);
		int start = steep ? y1 : x1, end = steep ? y2 : x2;
		int from = steep ? x1 : y1, to = steep ? x2 : y2;

		if (start > end)
		{
			start = steep ? y2 : x2;
			end = steep ? y1 : x1;
			from = steep ? x2 : y2;
			to = steep ? x1 : y1;
		}

		int width = steep ? rows : stride;
		int height = steep ? stride : rows;

		if (end < 0 || start >= width)
			return;

		// Advance the error to the first visible column without walking offscreen pixels.
		long length = (long) end - start;
		long rise = to >= from ? (long) to - from : (long) from - to;
		int step = to >= from ? 1 : -1;
		long error = length >> 1;

		if (start < 0)
		{
			// Double the column span each pass to avoid long division.
			int advance = 0;
			long remainder = rise;
			for (int skip = -start; skip != 0; skip >>>= 1)
			{
				if ((skip & 1) != 0)
				{
					from += advance;
					error += remainder;

					if (error >= length)
					{
						error -= length;
						from += step;
					}
				}

				advance += advance;
				remainder += remainder;

				if (remainder >= length)
				{
					remainder -= length;
					advance += step;
				}
			}

			start = 0;
		}

		int rgb = color.getRGB();
		for (int x = start; x <= end && x < width; x++)
		{
			if (from >= 0 && from < height)
				buffer.setRGB(steep ? from : x, steep ? x : from, rgb);

			error += rise;
			if (error >= length)
			{
				error -= length;
				from += step;
			}
		}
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

	public void dispose()
	{
		if (component != null && dirty)
		{
			if (pending != null)
				component.showImage(pending);
			else if (component.isShowing() && !AwtRenderer.render(buffer))
				component.showImage(target);

			pending = null;
			dirty = false;
		}
	}
}

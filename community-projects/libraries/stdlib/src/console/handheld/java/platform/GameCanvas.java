package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class GameCanvas
{
	public static final int LEFT = 37, RIGHT = 39, ACTION = 32, ESCAPE = 27, POINTER_BUTTON = 1;
	protected boolean separatePointer;
	private int canvasWidth, canvasHeight;
	private int scaleX, scaleY;

	protected void step()
	{
	}

	protected void draw()
	{
	}

	protected void keyChanged(int key, boolean pressed)
	{
	}

	protected void pointerMoved(int x, int y)
	{
	}

	protected void lostFocus()
	{
	}

	public static boolean hasPointer()
	{
		return WindowSystem.HAS_POINTER;
	}

	public final void run(String title, int width, int height)
	{
		if (width <= 0 || height <= 0 || width > 0x7FFFFFFF / Handheld.WIDTH || height > 0x7FFFFFFF / Handheld.CANVAS_HEIGHT)
			return;

		canvasWidth = width;
		canvasHeight = height;

		// Round up in 22-bit fixed point. For dimensions up to 2048 the error
		// stays below 1 / dimension, so truncation gives the same pixel edges.
		scaleX = width <= 2048 ? ((Handheld.WIDTH << 22) + width - 1) / width : 0;
		scaleY = height <= 2048 ? ((Handheld.CANVAS_HEIGHT << 22) + height - 1) / height : 0;

		Handheld.initCanvas();
		draw();

		int previous = 0, lastX = -1, lastY = -1;
		while (true)
		{
			int keys = Handheld.readKeys();
			int changed = keys ^ previous;
			int mask = separatePointer ? Handheld.ACTION : Handheld.ACTION | Handheld.TOUCH;
			boolean action = (keys & mask) != 0;

			if ((keys & Handheld.TOUCH) != 0)
			{
				int x = Handheld.pointerX() * canvasWidth / Handheld.WIDTH;
				int y = Handheld.pointerY() * canvasHeight / Handheld.CANVAS_HEIGHT;

				if ((previous & Handheld.TOUCH) == 0 || x != lastX || y != lastY)
					pointerMoved(x, y);

				lastX = x;
				lastY = y;
			}

			if ((changed & Handheld.LEFT) != 0)
				keyChanged(LEFT, (keys & Handheld.LEFT) != 0);

			if ((changed & Handheld.RIGHT) != 0)
				keyChanged(RIGHT, (keys & Handheld.RIGHT) != 0);

			if (separatePointer && (changed & Handheld.TOUCH) != 0)
				keyChanged(POINTER_BUTTON, (keys & Handheld.TOUCH) != 0);

			if (action != ((previous & mask) != 0))
				keyChanged(ACTION, action);

			previous = keys;
			step();
			draw();
		}
	}

	public final void fillRect(int x, int y, int width, int height, int color)
	{
		if (width <= 0 || height <= 0 || x <= -width || y <= -height || x >= canvasWidth || y >= canvasHeight)
			return;

		int start = x < 0 ? 0 : x, top = y < 0 ? 0 : y;
		int end = x > canvasWidth - width ? canvasWidth : x + width;
		int bottom = y > canvasHeight - height ? canvasHeight : y + height;

		if (scaleX != 0 && scaleY != 0)
		{
			start = start * scaleX >> 22;
			end = end * scaleX >> 22;
			top = top * scaleY >> 22;
			bottom = bottom * scaleY >> 22;
		}
		else
		{
			start = start * Handheld.WIDTH / canvasWidth;
			end = end * Handheld.WIDTH / canvasWidth;
			top = top * Handheld.CANVAS_HEIGHT / canvasHeight;
			bottom = bottom * Handheld.CANVAS_HEIGHT / canvasHeight;
		}

		if (end == start)
			end++;

		if (bottom == top)
			bottom++;

		int rgb = (color >> 19 & 31) | (color >> 6 & 0x3E0) | (color << 7 & 0x7C00);
		Handheld.fill(start, top, end - start, bottom - top, rgb);
	}
}

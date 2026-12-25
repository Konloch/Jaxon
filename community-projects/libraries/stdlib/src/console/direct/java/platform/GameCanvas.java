package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class GameCanvas
{
	public static final int LEFT = 37, RIGHT = 39, ACTION = 32, ESCAPE = 27, POINTER_BUTTON = 1;
	protected boolean separatePointer;
	private static final long STEP = 1000000000L / 60;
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
		if (width <= 0 || height <= 0 || width > 0x7FFFFFFF / (Handheld.WIDTH + 1) || height > 0x7FFFFFFF / (Handheld.HEIGHT + 1))
			return;

		canvasWidth = width;
		canvasHeight = height;

		// Rounding the scale down preserves the ceiling of every edge when
		// the accumulated error is smaller than one logical pixel fraction.
		scaleX = width <= 2048 ? (Handheld.WIDTH << 22) / width : 0;
		scaleY = height <= 2048 ? (Handheld.HEIGHT << 22) / height : 0;

		Screen.open(width, height);
		draw();

		long stamp = System.nanoTime(), elapsed = 0;
		int previous = 0;
		while (true)
		{
			Handheld.present();

			int keys = Handheld.readKeys();
			if ((keys & Handheld.EXIT) != 0)
				break;

			button(previous, keys, Handheld.LEFT, LEFT);
			button(previous, keys, Handheld.RIGHT, RIGHT);
			button(previous, keys, Handheld.ACTION, ACTION);
			previous = keys;

			long now = System.nanoTime();
			long delta = now - stamp;
			stamp = now;
			elapsed += delta > 100000000L ? 100000000L : delta;

			while (elapsed >= STEP)
			{
				step();
				elapsed -= STEP;
			}

			draw();
		}

		lostFocus();
		Screen.close();
	}

	private void button(int previous, int keys, int mask, int code)
	{
		boolean pressed = (keys & mask) != 0;
		if (pressed != ((previous & mask) != 0))
			keyChanged(code, pressed);
	}

	public final void fillRect(int x, int y, int width, int height, int color)
	{
		if (width <= 0 || height <= 0 || x <= -width || y <= -height || x >= canvasWidth || y >= canvasHeight)
			return;

		int start = x < 0 ? 0 : x, top = y < 0 ? 0 : y;
		int end = x > canvasWidth - width ? canvasWidth : x + width;
		int bottom = y > canvasHeight - height ? canvasHeight : y + height;

		// Round both edges up to select the same pixels as Screen's nearest-neighbor sampler.
		if (scaleX != 0 && scaleY != 0)
		{
			start = (start * scaleX + 0x3FFFFF) >> 22;
			end = (end * scaleX + 0x3FFFFF) >> 22;
			top = (top * scaleY + 0x3FFFFF) >> 22;
			bottom = (bottom * scaleY + 0x3FFFFF) >> 22;
		}
		else
		{
			start = (start * Handheld.WIDTH + canvasWidth - 1) / canvasWidth;
			end = (end * Handheld.WIDTH + canvasWidth - 1) / canvasWidth;
			top = (top * Handheld.HEIGHT + canvasHeight - 1) / canvasHeight;
			bottom = (bottom * Handheld.HEIGHT + canvasHeight - 1) / canvasHeight;
		}

		if (start == end || top == bottom)
			return;

		Handheld.fill(start, top, end - start, bottom - top, color);
	}
}

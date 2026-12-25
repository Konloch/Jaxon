package java.platform;

import java.awt.Canvas;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.event.*;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public abstract class GameCanvas extends Canvas implements KeyListener, MouseListener, MouseMotionListener, FocusListener
{
	public static final int LEFT = 37, RIGHT = 39, ACTION = 32, ESCAPE = 27, POINTER_BUTTON = 1;
	protected boolean separatePointer;
	private static final long STEP = 1000000000L / 60;
	private Frame frame;
	private GameBuffer image;
	private int keys;
	private long stamp, elapsed;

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
		if (frame != null && frame.isVisible())
			throw new IllegalStateException("Game is already running");

		if (image == null || image.getWidth() != width || image.getHeight() != height)
			image = new GameBuffer(width, height);
		else
			image.fill(0, 0, width, height, 0);

		setSize(width, height);

		if (frame == null)
		{
			Frame window = new Frame(title);
			window.add(this);
			frame = window;
			addKeyListener(this);
			addMouseListener(this);
			addMouseMotionListener(this);
			addFocusListener(this);
			frame.pack();
		}
		else
		{
			frame.setTitle(title);

			if (isPreferredSizeSet())
				frame.pack();
			else
				frame.setSize(width, height);
		}

		keys = 0;
		elapsed = 0;
		stamp = System.nanoTime();
		frame.setVisible(true);
		frame.run();
	}

	public final void fillRect(int x, int y, int width, int height, int color)
	{
		if (width <= 0 || height <= 0 || x <= -width || y <= -height || x >= image.getWidth() || y >= image.getHeight())
			return;

		int stride = image.getWidth();
		int start = Math.max(0, x), top = Math.max(0, y);
		int end = start + Math.min(stride - start, width - (start - x));
		int bottom = top + Math.min(image.getHeight() - top, height - (top - y));

		image.fill(start, top, end, bottom, color);
	}

	@Override
	public void paint(Graphics graphics)
	{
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
		image.present(this);
	}

	private void key(int code, boolean pressed)
	{
		int mask;

		if (code == LEFT)
			mask = 1;
		else if (code == RIGHT)
			mask = 2;
		else if (code == ACTION)
			mask = 4;
		else if (code == ESCAPE)
			mask = 16;
		else
			return;

		update(code, mask, pressed);
	}

	private void update(int code, int mask, boolean pressed)
	{
		int previous = keys;
		keys = pressed ? keys | mask : keys & ~mask;

		if (code == ACTION && !separatePointer)
			mask = 12;

		if (((previous & mask) != 0) != ((keys & mask) != 0))
			keyChanged(code, pressed);
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
		key(event.getKeyCode(), true);
	}

	@Override
	public void keyReleased(KeyEvent event)
	{
		key(event.getKeyCode(), false);
	}

	@Override
	public void mousePressed(MouseEvent event)
	{
		mouseMoved(event);
		update(separatePointer ? POINTER_BUTTON : ACTION, 8, true);
	}

	@Override
	public void mouseReleased(MouseEvent event)
	{
		update(separatePointer ? POINTER_BUTTON : ACTION, 8, false);
	}

	@Override
	public void mouseMoved(MouseEvent event)
	{
		int width = getWidth(), height = getHeight();
		if (width <= 0 || height <= 0)
			return;

		pointerMoved(event.getX() * image.getWidth() / width, event.getY() * image.getHeight() / height);
	}

	@Override
	public void mouseDragged(MouseEvent event)
	{
		mouseMoved(event);
	}

	@Override
	public void focusLost(FocusEvent event)
	{
		keys = 0;
		lostFocus();
	}

	@Override
	public void focusGained(FocusEvent event)
	{
	}

	@Override
	public void keyTyped(KeyEvent event)
	{
	}

	@Override
	public void mouseClicked(MouseEvent event)
	{
	}

	@Override
	public void mouseEntered(MouseEvent event)
	{
	}

	@Override
	public void mouseExited(MouseEvent event)
	{
	}
}

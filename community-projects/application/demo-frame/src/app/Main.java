package app;

import java.awt.Canvas;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main extends Canvas implements MouseMotionListener, KeyListener
{
	private static final int XRES = 640, YRES = 360, HORIZON = 208, RADIUS = 58;
	private final BufferedImage image = new BufferedImage(XRES, YRES, BufferedImage.TYPE_INT_ARGB);
	private final int[] pixels = image.getRaster().getDataBuffer().getData();
	private int sunX = XRES / 2, sunY = 145, tick;
	private boolean paused;

	public static void main(String[] args)
	{
		Frame frame = new Frame("Sunset");
		Main canvas = new Main();
		canvas.setSize(XRES, YRES);
		canvas.addMouseMotionListener(canvas);
		canvas.addKeyListener(canvas);

		frame.add(canvas);
		frame.pack();
		frame.setVisible(true);
		frame.run();
	}

	@Override
	public void paint(Graphics g)
	{
		if (!paused)
			tick++;

		for (int y = 0; y < HORIZON; y++)
		{
			int sky = y < 128 ? blend(0x131038, 0xBB467C, y * 2) : blend(0xBB467C, 0xFFAA63, (y - 128) * 256 / (HORIZON - 128));
			int sun = blend(0xFFFDC4, 0xFF733E, y);
			int dy = y - sunY;
			int span = RADIUS * RADIUS - dy * dy;

			int index = y * XRES;
			for (int x = 0; x < XRES; x++)
			{
				int dx = x - sunX;
				pixels[index++] = dx * dx <= span ? sun : sky;
			}
		}

		for (int i = 1; i <= 90; i++)
		{
			int x = i * 173 % XRES;
			int y = i * i * 13 % 103;
			int dx = x - sunX, dy = y - sunY;
			if (dx * dx + dy * dy > RADIUS * RADIUS)
				pixels[y * XRES + x] = 0xFFFFDBCC;
		}

		// Reflect the sky with a different horizontal shift for each strip of water.
		for (int y = HORIZON; y < YRES; y++)
		{
			int depth = y - HORIZON;
			int wave = (depth * depth * 13 + tick * 3) & 127;
			int offset = wave < 64 ? wave - 32 : 96 - wave;
			int shift = offset * (depth + 16) / 192;
			int row = (HORIZON - 1 - depth) * XRES;
			int shade = 80 + depth + offset / 2;

			int index = y * XRES;
			for (int x = 0; x < XRES; x++)
			{
				int sample = x + shift;
				if (sample < 0 || sample >= XRES)
					sample = x;

				pixels[index++] = blend(pixels[row + sample], 0x0C1137, shade);
			}
		}

		present(image);
	}

	private static int blend(int a, int b, int amount)
	{
		int inverse = 256 - amount;
		int rb = (a & 0xFF00FF) * inverse + (b & 0xFF00FF) * amount;
		int green = (a & 0xFF00) * inverse + (b & 0xFF00) * amount;
		return 0xFF000000 | (rb >>> 8 & 0xFF00FF) | (green >>> 8 & 0xFF00);
	}

	@Override
	public void mouseMoved(MouseEvent event)
	{
		if (getWidth() <= 0 || getHeight() <= 0)
			return;

		sunX = event.getX() * XRES / getWidth();
		sunY = event.getY() * YRES / getHeight();
	}

	@Override
	public void mouseDragged(MouseEvent event)
	{
		mouseMoved(event);
	}

	@Override
	public void keyReleased(KeyEvent event)
	{
		if (event.getKeyCode() == KeyEvent.VK_SPACE)
			paused = !paused;
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
	}

	@Override
	public void keyTyped(KeyEvent event)
	{
	}
}

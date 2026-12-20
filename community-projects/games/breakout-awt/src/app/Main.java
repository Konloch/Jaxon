package app;

import java.awt.Canvas;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.event.*;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main extends Canvas implements KeyListener, MouseListener, MouseMotionListener, FocusListener
{
	private static final long STEP = 1000000000L / 60;
	private final BufferedImage image = new BufferedImage(Game.IMAGE_WIDTH, Game.IMAGE_HEIGHT, BufferedImage.TYPE_INT_ARGB);
	private final Game game = new Game(image.getRaster().getDataBuffer().getData());
	private boolean spacePressed;
	private long stamp, elapsed;

	public static void main(String[] args)
	{
		Frame frame = new Frame("Jaxon Breakout");
		Main canvas = new Main();
		canvas.setSize(Game.IMAGE_WIDTH, Game.IMAGE_HEIGHT);
		canvas.addKeyListener(canvas);
		canvas.addMouseListener(canvas);
		canvas.addMouseMotionListener(canvas);
		canvas.addFocusListener(canvas);

		frame.add(canvas);
		frame.pack();
		frame.setVisible(true);
		frame.run();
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
			game.step();
			elapsed -= STEP;
		}

		game.draw();
		present(image);
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
		int key = event.getKeyCode();

		if (key == KeyEvent.VK_LEFT)
			game.left = true;
		else if (key == KeyEvent.VK_RIGHT)
			game.right = true;
		else if (key == KeyEvent.VK_SPACE && !spacePressed)
		{
			spacePressed = true;
			game.action();
		}
	}

	@Override
	public void keyReleased(KeyEvent event)
	{
		int key = event.getKeyCode();

		if (key == KeyEvent.VK_LEFT)
			game.left = false;
		else if (key == KeyEvent.VK_RIGHT)
			game.right = false;
		else if (key == KeyEvent.VK_SPACE)
			spacePressed = false;
	}

	@Override
	public void mousePressed(MouseEvent event)
	{
		mouseMoved(event);
		game.action();
	}

	@Override
	public void mouseReleased(MouseEvent event)
	{
	}

	@Override
	public void mouseMoved(MouseEvent event)
	{
		int width = getWidth();
		if (width <= 0)
			return;

		game.move(event.getX() * Game.WIDTH / width);
	}

	@Override
	public void mouseDragged(MouseEvent event)
	{
		mouseMoved(event);
	}

	@Override
	public void focusLost(FocusEvent event)
	{
		spacePressed = false;
		game.pause();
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

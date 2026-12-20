package app;

import java.awt.Canvas;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.event.*;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main extends Canvas implements KeyListener, MouseListener, MouseMotionListener, FocusListener
{
	@CompileTime
	private static final boolean DS = MAGIC.getPlatform().equals("nds");

	@CompileTime
	private static final boolean LARGE = MAGIC.getPlatform().equals("windows") || MAGIC.getPlatform().equals("linux") ||
			MAGIC.getPlatform().equals("wasm32") || MAGIC.getPlatform().equals("switch");

	@CompileTime
	private static final boolean RETAINED = MAGIC.getPlatform().equals("gba") || MAGIC.getPlatform().equals("nds") ||
			MAGIC.getPlatform().equals("ps1") || MAGIC.getPlatform().equals("n64");

	private static final int NIGHT = 0, POSITION = 1, RESET = 2;
	private final BufferedImage image = new BufferedImage(LARGE ? 720 : 240, LARGE ? 480 : 160, BufferedImage.TYPE_INT_ARGB);
	private final Panel panel = new Panel(image);
	private int selected, position = 6;
	private boolean night, dragging, held;

	public static void main(String[] args)
	{
		Frame frame = new Frame("Jaxon Frame");
		Main canvas = new Main();
		canvas.setSize(canvas.image.getWidth(), DS ? 320 : canvas.image.getHeight());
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
		if (panel.draw(selected, night, position) || !RETAINED)
			present(image);
	}

	private void setPosition(int value)
	{
		position = Math.max(0, Math.min(8, value));
	}

	private void activate()
	{
		if (selected == NIGHT)
			night = !night;
		else if (selected == POSITION)
			position = position == 8 ? 0 : position + 1;
		else
		{
			night = false;
			position = 6;
			selected = NIGHT;
		}
	}

	@Override
	public void keyPressed(KeyEvent event)
	{
		int key = event.getKeyCode();

		if (key == KeyEvent.VK_UP)
			selected = selected == NIGHT ? RESET : selected - 1;
		else if (key == KeyEvent.VK_DOWN)
			selected = selected == RESET ? NIGHT : selected + 1;
		else if (key == KeyEvent.VK_LEFT || key == KeyEvent.VK_RIGHT)
		{
			selected = POSITION;
			setPosition(position + (key == KeyEvent.VK_LEFT ? -1 : 1));
		}
		else if (key == KeyEvent.VK_SPACE || key == KeyEvent.VK_ENTER)
		{
			if (!held)
				activate();

			held = true;
		}
	}

	@Override
	public void keyReleased(KeyEvent event)
	{
		if (event.getKeyCode() == KeyEvent.VK_SPACE || event.getKeyCode() == KeyEvent.VK_ENTER)
			held = false;
	}

	@Override
	public void mousePressed(MouseEvent event)
	{
		if (getWidth() <= 0 || getHeight() <= 0)
			return;

		int x = event.getX() * 240 / getWidth(), y = event.getY() * 160 / getHeight();

		if (x < 22 || x >= 218 || y < 83 || y >= 143)
			return;

		selected = (y - 83) / 20;
		dragging = selected == POSITION;

		if (dragging)
			mouseDragged(event);
		else
			activate();
	}

	@Override
	public void mouseDragged(MouseEvent event)
	{
		if (dragging && getWidth() > 0)
		{
			int x = event.getX() * 240 / getWidth();
			setPosition((x - 107) / 12);
		}
	}

	@Override
	public void mouseReleased(MouseEvent event)
	{
		dragging = false;
	}

	@Override
	public void focusLost(FocusEvent event)
	{
		dragging = held = false;
	}

	@Override
	public void keyTyped(KeyEvent event)
	{
	}

	@Override
	public void focusGained(FocusEvent event)
	{
	}

	@Override
	public void mouseMoved(MouseEvent event)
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

package app;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main extends Canvas
{
	private final BufferedImage image = new BufferedImage(Demo.WIDTH, Demo.HEIGHT, BufferedImage.TYPE_INT_ABGR);

	public static void main(String[] args)
	{
		Main canvas = new Main();
		canvas.setSize(Demo.WIDTH, Demo.HEIGHT);

		Frame frame = new Frame(Demo.TITLE);
		frame.add(canvas);
		frame.pack();
		frame.setVisible(true);
		frame.run();
	}

	private Main()
	{
		Graphics g = image.getGraphics();

		try
		{
			g.setColor(new Color(Demo.BACKGROUND));
			g.fillRect(0, 0, Demo.WIDTH, Demo.HEIGHT);
		}
		finally
		{
			g.dispose();
		}
	}

	@Override
	public void paint(Graphics g)
	{
		present(image);
	}
}

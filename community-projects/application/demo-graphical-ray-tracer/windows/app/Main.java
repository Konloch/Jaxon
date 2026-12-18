package app;

import java.awt.Canvas;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.image.BufferedImage;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main extends Canvas
{
	private final Renderer renderer = new Renderer();
	private final BufferedImage image = new BufferedImage(Renderer.WIDTH, Renderer.HEIGHT, BufferedImage.TYPE_INT_RGB, renderer.pixels, 0);
	private int lines;

	public static void main(String[] args)
	{
		Main canvas = new Main();
		canvas.setSize(Renderer.WIDTH, Renderer.HEIGHT);

		Frame frame = new Frame("Jaxon Ray Tracer");
		frame.add(canvas);
		frame.pack();
		frame.setVisible(true);
		frame.run();
	}

	@Override
	public void paint(Graphics g)
	{
		for (int i = 0; i < 4 && lines < Renderer.HEIGHT; i++)
		{
			renderer.renderLine();
			lines++;
		}

		present(image);
	}
}

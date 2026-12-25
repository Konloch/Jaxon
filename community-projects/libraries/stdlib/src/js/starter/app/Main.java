package app;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Frame;
import java.awt.Graphics;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main extends Canvas
{
	private final Color background = new Color(0x101C2E);
	private final Color accent = new Color(0x47E5C2);
	private int tick;

	public static void main(String[] args)
	{
		Frame frame = new Frame("Hello Jaxon");
		Main canvas = new Main();
		canvas.setSize(640, 360);

		frame.add(canvas);
		frame.pack();
		frame.setVisible(true);
		frame.run();
	}

	@Override
	public void paint(Graphics g)
	{
		g.setColor(background);
		g.fillRect(0, 0, getWidth(), getHeight());

		g.setColor(accent);
		for (int i = 0; i < 19; i++)
		{
			int phase = (tick + i * 6) & 127;
			int height = 16 + (phase < 64 ? phase : 127 - phase) * 2;
			g.fillRect(getWidth() / 2 + (i - 9) * 18 - 6, (getHeight() - height) / 2, 12, height);
		}

		tick++;
	}
}

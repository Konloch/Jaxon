package app;

import java.platform.GameCanvas;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main extends GameCanvas
{
	private boolean held;

	public static void main(String[] args)
	{
		new Main().run("Hello", 320, 240);
	}

	@Override
	protected void keyChanged(int key, boolean pressed)
	{
		if (key == ACTION)
			held = pressed;
	}

	@Override
	protected void draw()
	{
		fillRect(0, 0, 320, 240, held ? 0xFF00FF00 : 0xFFFF0000);
	}
}

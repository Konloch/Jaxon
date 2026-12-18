package app;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class Renderer
{
	static final int WIDTH = 800, HEIGHT = 600;

	final int[] pixels = new int[WIDTH * HEIGHT];
	private final int[] row = new int[WIDTH];
	private final RayTrace tracer = new RayTrace(new Scene());
	private final CalcTAinfo info = new CalcTAinfo();

	Renderer()
	{
		tracer.init(WIDTH, HEIGHT);
	}

	void renderLine()
	{
		tracer.renderLine(row, info);
		System.arraycopy(row, 0, pixels, info.y * WIDTH, WIDTH);
		info.y++;
	}
}

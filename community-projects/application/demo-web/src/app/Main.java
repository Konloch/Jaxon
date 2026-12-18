package app;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class Main
{
	public static void main(String[] args)
	{
		System.out.println("Hello from Jaxon!");
	}

	@Export
	public static double frameTime(int fps)
	{
		return fps > 0 ? 1000.0 / fps : 0.0;
	}
}

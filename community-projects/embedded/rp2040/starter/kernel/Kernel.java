package kernel;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class Kernel
{
	public static void main()
	{
		MAGIC.doStaticInit();
		Board.setup();

		while (true)
		{
			Board.toggle();
			Board.delay(500);
		}
	}
}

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

		String message = "Hello from Jaxon!\r\n";
		for (int i = 0; i < message.length(); i++)
			Board.write(message.charAt(i));
	}
}

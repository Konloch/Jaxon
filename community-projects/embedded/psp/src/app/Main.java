package app;

import psp.Console;
import psp.Input;
import psp.Kernel;
import psp.Video;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main
{
	public static void main(String[] args)
	{
		Console.init();
		Input.init();
		Console.println("Hello from Jaxon");
		Console.println("Press Cross or Start to exit.");

		while ((Input.readKeys() & (Input.CROSS | Input.START)) == 0)
			Video.waitForVBlank();

		Kernel.exit();
	}
}

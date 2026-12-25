package app;

import ogc.Console;
import ogc.Input;
import ogc.Video;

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
		Console.println("Press and release A to exit.");

		while ((Input.read() & Input.A) == 0)
			Video.waitForVBlank();

		Console.println("A pressed");

		while ((Input.read() & Input.A) != 0)
			Video.waitForVBlank();

		Input.close();
	}
}

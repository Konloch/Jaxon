package app;

import n64.Console;
import n64.Input;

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

		while (true)
		{
			Input.update();

			if (Input.pressed() != 0)
				Console.println("Button pressed");

			if (Input.released() != 0)
				break;
		}

		Input.close();
		Console.close();
	}
}

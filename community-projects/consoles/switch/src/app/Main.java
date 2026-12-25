package app;

import nx.Console;
import nx.Input;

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

		while (Input.appletMainLoop())
		{
			Input.update();
			Console.update();

			if (Input.pressed() != 0)
				break;
		}

		Console.close();
	}
}

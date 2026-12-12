package kernel;

import app.Main;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class Kernel
{
	public static void main()
	{
		Backend.setup();

		Main.main(System._system.getCommandLineArgs());
		System.exit(0);
	}
}

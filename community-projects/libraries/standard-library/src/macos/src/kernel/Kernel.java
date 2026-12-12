package kernel;

import app.Main;

/**
 * @author S. Frenz
 * @since 12/10/2026
 */
public class Kernel
{
	public static void main()
	{
		Backend.setup();

		Main.main(System._system.getCommandLineArgs());
	}
}

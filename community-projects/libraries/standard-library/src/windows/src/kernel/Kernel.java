package kernel;

import app.Main;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class Kernel
{
	public static void main() throws Throwable
	{
		Backend.setup();
		MAGIC.doStaticInit();

		Main.main(System._system.getCommandLineArgs());
		System.exit(0);
	}
}

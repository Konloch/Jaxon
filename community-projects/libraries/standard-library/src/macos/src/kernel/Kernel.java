package kernel;

import app.Main;

/**
 * @author S. Frenz
 * @since 12/10/2026
 */
public class Kernel
{
	public static void main() throws Throwable
	{
		Backend.setup();
		MAGIC.doStaticInit();

		Main.main(System._system.getCommandLineArgs());
	}
}

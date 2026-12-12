package kernel;

import app.Main;
import kernel.windows.WinSystem;

/**
 * @author S. Frenz
 */
public class Kernel
{
	public static void main()
	{
		System._system = new WinSystem();

		Main.main(new String[0]);
	}
}

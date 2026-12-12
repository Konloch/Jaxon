package kernel;

import app.Main;
import kernel.linux.LinSystem;

/**
 * @author S. Frenz
 */
public class Kernel
{
	public static void main()
	{
		System._system = new LinSystem();

		Main.main(new String[0]);
	}
}

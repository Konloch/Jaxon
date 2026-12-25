package kernel;

import app.Main;
import java.platform.IOS;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class Kernel
{
	public static void main() throws Throwable
	{
		Backend.setup();
		MAGIC.doStaticInit();

		IOS.launch();
	}

	public static void start()
	{
		try
		{
			Main.main(Backend.getCommandLineArgs());
		}
		catch (Throwable e)
		{
			// Never unwind an application exception through UIKit.
			System.err.println(e.toString());
		}
	}
}

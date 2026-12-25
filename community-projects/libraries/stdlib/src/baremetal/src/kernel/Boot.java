package kernel;

import app.Main;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public class Boot
{
	public static void main() throws Throwable
	{
		MAGIC.inline(0xFA); //cli
		MAGIC.doStaticInit();

		Main.main(new String[0]);
		System.exit(0);
	}
}

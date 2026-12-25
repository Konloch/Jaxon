package kernel;

import java.platform.Platform;
import kernel.linux.LinClock;
import kernel.linux.LinFileSystem;
import kernel.linux.LinLibraries;
import kernel.linux.LinNetwork;
import rte.AndroidConsole;
import rte.AndroidServices;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class Backend
{
	static String[] getCommandLineArgs()
	{
		return new String[0];
	}

	static void setup()
	{
		AndroidServices services = new AndroidServices();

		Platform.console(new AndroidConsole()).fileSystem(new LinFileSystem(services))
				.network(new LinNetwork()).clock(new LinClock())
				.environment(services).process(services).permissions(services)
				.libraries(new LinLibraries()).define();
	}
}

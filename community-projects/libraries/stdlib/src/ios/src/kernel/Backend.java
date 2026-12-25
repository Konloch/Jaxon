package kernel;

import java.platform.Platform;
import kernel.macos.MacNetwork;
import kernel.macos.MacClock;
import kernel.macos.MacLibraries;
import kernel.macos.MacFileSystem;
import rte.MacConsole;
import rte.CurlHttp;
import rte.IosServices;

/**
 * @author Konloch
 * @date 12/22/2026
 */
class Backend
{
	static String[] getCommandLineArgs()
	{
		return new String[0];
	}

	static void setup()
	{
		IosServices services = new IosServices();

		Platform.console(new MacConsole()).fileSystem(new MacFileSystem(services))
				.network(new MacNetwork()).clock(new MacClock())
				.environment(services).process(services).permissions(services)
				.libraries(new MacLibraries()).http(new CurlHttp("/usr/lib/libcurl.4.dylib")).define();
	}
}

package kernel;

import java.platform.Platform;
import kernel.macos.MacNetwork;
import kernel.macos.MacClock;
import kernel.macos.MacLibraries;
import kernel.macos.MacFileSystem;
import rte.MacConsole;
import rte.MacFile;
import rte.CurlHttp;
import rte.MacServices;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Backend
{
	static String[] getCommandLineArgs()
	{
		return MacFile.arguments();
	}

	static void setup()
	{
		MacServices services = new MacServices();

		Platform.console(new MacConsole()).fileSystem(new MacFileSystem(services))
				.network(new MacNetwork()).clock(new MacClock())
				.environment(services).process(services).permissions(services)
				.libraries(new MacLibraries()).http(new CurlHttp("/usr/lib/libcurl.4.dylib")).define();
	}
}

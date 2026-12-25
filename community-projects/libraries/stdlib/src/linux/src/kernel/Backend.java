package kernel;

import java.platform.Platform;
import kernel.linux.LinNetwork;
import kernel.linux.LinClock;
import kernel.linux.LinLibraries;
import kernel.linux.LinFileSystem;
import rte.LinConsole;
import rte.LinFile;
import rte.CurlHttp;
import rte.LinServices;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Backend
{
	static String[] getCommandLineArgs()
	{
		return LinFile.arguments();
	}

	static void setup()
	{
		LinServices services = new LinServices();

		Platform.console(new LinConsole()).fileSystem(new LinFileSystem(services))
				.network(new LinNetwork()).clock(new LinClock())
				.environment(services).process(services).permissions(services)
				.libraries(new LinLibraries()).http(new CurlHttp("libcurl.so.4")).define();
	}
}

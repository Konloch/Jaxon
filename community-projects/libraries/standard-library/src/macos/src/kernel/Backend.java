package kernel;

import java.platform.Platform;
import kernel.macos.MacClock;
import kernel.macos.MacLibraries;
import kernel.macos.MacSystem;
import rte.CurlHttp;
import rte.MacServices;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Backend
{
	static void setup()
	{
		System._system = new MacSystem();

		MacServices services = new MacServices();
		Platform.console(System._system).fileSystem(System._system)
				.network(System._system.network).clock(new MacClock())
				.process(services).files(services).permissions(services)
				.libraries(new MacLibraries()).http(new CurlHttp("/usr/lib/libcurl.4.dylib")).define();
	}
}

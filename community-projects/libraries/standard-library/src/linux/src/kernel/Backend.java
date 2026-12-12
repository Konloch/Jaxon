package kernel;

import java.platform.Platform;
import kernel.linux.LinClock;
import kernel.linux.LinLibraries;
import kernel.linux.LinSystem;
import rte.CurlHttp;
import rte.LinServices;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Backend
{
	static void setup()
	{
		System._system = new LinSystem();
		LinServices services = new LinServices();

		Platform.console(System._system).fileSystem(System._system)
				.network(System._system.network).clock(new LinClock())
				.process(services).files(services).permissions(services)
				.libraries(new LinLibraries()).http(new CurlHttp("libcurl.so.4")).define();
	}
}

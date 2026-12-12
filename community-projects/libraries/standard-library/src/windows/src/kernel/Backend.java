package kernel;

import java.platform.Platform;
import kernel.windows.WinClock;
import kernel.windows.WinServices;
import kernel.windows.WinHttp;
import kernel.windows.WinLibraries;
import kernel.windows.WinSystem;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Backend
{
	static void setup()
	{
		System._system = new WinSystem();

		WinServices services = new WinServices();
		Platform.console(System._system).fileSystem(System._system)
				.network(System._system.network).clock(new WinClock())
				.process(services).files(services).installation(services)
				.libraries(new WinLibraries()).http(new WinHttp()).define();
	}
}

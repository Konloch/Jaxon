package kernel;

import java.platform.Platform;
import kernel.windows.WinNetwork;
import kernel.windows.WinClock;
import kernel.windows.WinServices;
import kernel.windows.WinHttp;
import kernel.windows.WinLibraries;
import kernel.windows.WinFileSystem;
import kernel.windows.Win32;
import kernel.windows.WinConsole;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class Backend
{
	static String[] getCommandLineArgs()
	{
		return Win32.getCommandLineArgs();
	}

	static void setup()
	{
		WinServices services = new WinServices();

		Platform.console(new WinConsole()).fileSystem(new WinFileSystem(services))
				.network(new WinNetwork()).clock(new WinClock())
				.environment(services).process(services).windows(services)
				.libraries(new WinLibraries()).http(new WinHttp()).define();
	}
}

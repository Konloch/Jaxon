package kernel;

import java.platform.Platform;
import kernel.linux.Linux;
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
 * @date 12/22/2026
 */
class Backend
{
	static String[] getCommandLineArgs()
	{
		return LinFile.arguments();
	}

	static void setup()
	{
		//FreeBSD libc resolves environ and __progname in the executable.
		long argc = Linux.argument(0);
		long environment = Linux.stack() + (argc + 2) * MAGIC.ptrSize;

		if (MAGIC.ptrSize == 8)
			MAGIC.wMem64(MAGIC.imageBase - 32, environment);
		else
			MAGIC.wMem32(MAGIC.imageBase - 16, (int) environment);

		if (argc > 0)
		{
			long name = Linux.argument(1);
			for (long p = name; Linux.readByte(p) != 0; p++)
				if (Linux.readByte(p) == '/')
					name = p + 1;

			if (MAGIC.ptrSize == 8)
				MAGIC.wMem64(MAGIC.imageBase - 40, name);
			else
				MAGIC.wMem32(MAGIC.imageBase - 20, (int) name);
		}

		LinServices services = new LinServices();

		Platform.console(new LinConsole()).fileSystem(new LinFileSystem(services))
				.network(new LinNetwork()).clock(new LinClock())
				.environment(services).process(services).permissions(services)
				.libraries(new LinLibraries()).http(new CurlHttp("libcurl.so.4")).define();
	}
}

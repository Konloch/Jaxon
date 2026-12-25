package java.platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class SystemBackend
{
	static Console console()
	{
		return null;
	}

	static Clock clock()
	{
		throw new UnsupportedOperationException("No clock available");
	}

	static Environment environment()
	{
		throw new UnsupportedOperationException("No environment provider available");
	}

	static char separator()
	{
		// Desktop startup registers its native file system before static initialization.
		return '/';
	}

	static void exit(int status)
	{
		rte.DynamicRuntime.exit(status);
	}
}

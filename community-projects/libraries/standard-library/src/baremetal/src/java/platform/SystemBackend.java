package java.platform;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class SystemBackend implements Environment
{
	static Console console()
	{
		return new PCConsole();
	}

	static Clock clock()
	{
		return new PCClock();
	}

	static Environment environment()
	{
		return new SystemBackend();
	}

	@Override
	public String platform()
	{
		return "baremetal";
	}

	@Override
	public String architecture()
	{
		return MAGIC.ptrSize == 8 ? "amd64" : "x86";
	}

	@Override
	public String lineSeparator()
	{
		return "\n";
	}

	@Override
	public String userHome()
	{
		return null;
	}

	@Override
	public String userName()
	{
		return null;
	}

	@Override
	public String getenv(String name)
	{
		return null;
	}

	static char separator()
	{
		return '/';
	}

	static void exit(int status)
	{
		rte.DynamicRuntime.exit(status);
	}
}

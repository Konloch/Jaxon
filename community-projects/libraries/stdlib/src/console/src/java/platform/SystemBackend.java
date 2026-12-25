package java.platform;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class SystemBackend implements Environment, Clock
{
	private static final SystemBackend instance = new SystemBackend();

	static Console console()
	{
		return new NativeConsole();
	}

	static Clock clock()
	{
		return instance;
	}

	static Environment environment()
	{
		return instance;
	}

	@CompileTime
	private static final String PLATFORM = MAGIC.getPlatform();
	@CompileTime
	private static final boolean POWERPC = PLATFORM.equals("gamecube") || PLATFORM.equals("wii") || PLATFORM.equals("wiiu") || PLATFORM.equals("ps3") || PLATFORM.equals("xbox360");
	@CompileTime
	private static final boolean EXIT = !PLATFORM.equals("ps1");

	private static final int[] time = new int[5];

	@Link("exit")
	private static native void terminate(int status);

	@Override
	public String getenv(String name)
	{
		return null;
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
	public String platform()
	{
		return PLATFORM;
	}

	@Override
	public String architecture()
	{
		if (PLATFORM.equals("ps4") || PLATFORM.equals("xboxone") || PLATFORM.equals("xboxseries"))
			return "amd64";

		if (PLATFORM.equals("xbox"))
			return "x86";

		if (POWERPC)
			return "ppc";

		if (PLATFORM.equals("switch"))
			return "arm64";

		if (PLATFORM.equals("n64") || PLATFORM.equals("ps1") || PLATFORM.equals("ps2") || PLATFORM.equals("psp"))
			return "mips";

		return "arm";
	}

	static char separator()
	{
		return '/';
	}

	static void exit(int status)
	{
		if (EXIT)
			terminate(status);
		else
			throw new UnsupportedOperationException("No process exit service");
	}

	@Override
	public long currentTimeMillis()
	{
		// Newlib aligns timeval to eight bytes and stores a 64-bit time_t first.
		int index = ((int) MAGIC.addr(time[0]) & 4) >>> 2;
		if (ConsoleClock.gettimeofday(MAGIC.addr(time[index]), 0) != 0)
			throw new UnsupportedOperationException("Real-time clock unavailable");

		int high = time[POWERPC ? index : index + 1];
		int low = time[POWERPC ? index + 1 : index];
		long seconds = ((long) high << 32) | (low & 0xFFFFFFFFL);
		return seconds * 1000L + time[index + 2] / 1000;
	}

	@Override
	public long nanoTime()
	{
		return ConsoleClock.nanoTime();
	}
}

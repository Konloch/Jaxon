package java.platform;

import rte.WasmSystem;

/**
 * @author Konloch
 * @date 12/18/2026
 */
final class SystemBackend implements Environment, Clock, Console
{
	private static final SystemBackend instance = new SystemBackend();

	static Console console()
	{
		return instance;
	}

	static Clock clock()
	{
		return instance;
	}

	static Environment environment()
	{
		return instance;
	}

	@Override
	public void print(int stream, int value)
	{
		WasmSystem.printChar(stream, value);
	}

	@Override
	public boolean utf16()
	{
		return true;
	}

	@Override
	public java.io.InputStream standardInput()
	{
		throw new UnsupportedOperationException("No standard input available");
	}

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
		return "WebAssembly";
	}

	@Override
	public String architecture()
	{
		return MAGIC.ptrSize == 8 ? "wasm64" : "wasm32";
	}

	static char separator()
	{
		return '/';
	}

	static void exit(int status)
	{
		throw new UnsupportedOperationException("No process exit service");
	}

	@Override
	public long currentTimeMillis()
	{
		return WasmSystem.currentTimeMillis();
	}

	@Override
	public long nanoTime()
	{
		return WasmSystem.nanoTime();
	}
}

package java.platform;

import rte.WasmSystem;

/**
 * @author Konloch
 * @date 12/19/2026
 */
final class SystemBackend implements Environment, Clock, Console
{
	private static final SystemBackend instance = new SystemBackend();
	private final WasmSystem.StandardInput input = new WasmSystem.StandardInput();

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
		WasmSystem.write(stream, value);
	}

	@Override
	public boolean utf16()
	{
		return false;
	}

	@Override
	public java.io.InputStream standardInput()
	{
		return input;
	}

	@Override
	public String getenv(String name)
	{
		return WasmSystem.getenv(name);
	}

	@Override
	public String lineSeparator()
	{
		return "\n";
	}

	@Override
	public String userHome()
	{
		return getenv("HOME");
	}

	@Override
	public String userName()
	{
		return getenv("USER");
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
		WasmSystem.proc_exit(status);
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

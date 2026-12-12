package kernel.macos;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class NativeBridge
{
	//The ARM64 Mach-O backend maps executable code above the writable method objects.
	private static final long EXECUTION_BIAS = 0x02000000L;
	private static long bindings;

	static long callback()
	{
		long table = 0;
		MAGIC.inline32(0xF81F83B5); //stur x21,[x29,#-8]
		bindings = table;

		long unit = MAGIC.cast2Ref(MAGIC.clssDesc("NativeBridge"));
		long method = MAGIC.rMem64(unit + MAGIC.mthdOff("NativeBridge", "dispatch"));
		return method + MAGIC.getCodeOff() + EXECUTION_BIAS;
	}

	@SJC.NoInline
	private static long dispatch()
	{
		long a = 0, b = 0, c = 0, d = 0;

		//A parameterless SJC method leaves the C argument registers intact on entry.
		MAGIC.inline32(0xA9BE53F3, 0xF9000BF5); //save x19, x20 and x21
		MAGIC.inline32(0xA93F03A1, 0xA93E0BA3); //store x0 through x3 in a through d

		long table = bindings;
		MAGIC.inline32(0xF85D83B5); //ldur x21,[x29,#-40]

		long result = NativeCallback.dispatch(a, b, c, d);
		MAGIC.inline32(0xF9400BF5, 0xA8C253F3); //restore x21, x19 and x20
		return result;
	}
}

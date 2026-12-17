package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class ArmCallback
{
	public static long address()
	{
		long method = MAGIC.rMem64(MAGIC.cast2Ref(MAGIC.clssDesc("ArmCallback")) + MAGIC.mthdOff("ArmCallback", "dispatch"));
		return method + MAGIC.getCodeOff();
	}

	@SJC.NoInline
	private static long dispatch()
	{
		long a = 0, b = 0, c = 0, d = 0;

		MAGIC.inline32(0xA9BF53F3); //save x19 and x20
		MAGIC.inline32(0xA93F03A1, 0xA93E0BA3); //store x0 through x3 in a through d

		long result = NativeCallback.dispatch(a, b, c, d);
		MAGIC.inline32(0xA8C153F3); //restore x19 and x20
		return result;
	}
}

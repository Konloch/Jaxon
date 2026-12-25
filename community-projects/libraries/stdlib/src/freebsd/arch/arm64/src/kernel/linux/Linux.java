package kernel.linux;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class Linux
{
	public static final String ARCH = "arm64";
	private static final int CLOSE = 6, EINTR = -4;

	public static long stack()
	{
		return MAGIC.rMem64(MAGIC.imageBase - 8);
	}

	public static long argument(int index)
	{
		return MAGIC.rMem64(stack() + index * 8L);
	}

	public static byte readByte(long address)
	{
		return MAGIC.rMem8(address);
	}

	public static long seek(int handle, long offset, int origin)
	{
		return call(478, handle, offset, origin);
	}

	public static long syscall(int number, long a, long b, long c, long d, long e, long f)
	{
		long result = 0;

		MAGIC.inline32(0xF9403BA8); //syscall number in x8
		MAGIC.inline32(0xF94033A0, 0xF9402BA1, 0xF94023A2); //a, b, c
		MAGIC.inline32(0xF9401BA3, 0xF94013A4, 0xF9400BA5); //d, e, f
		MAGIC.inline32(0xD4000001); //svc #0
		MAGIC.inline32(0xDA803400); //cneg x0,x0,cs returns -errno on carry
		MAGIC.inline32(0xF81F83A0); //stur x0,[x29,#-8]

		return result;
	}

	public static long call(int number, long a, long b, long c)
	{
		long result;
		do
		{
			result = syscall(number, a, b, c, 0, 0, 0);
		} while (result == EINTR && number != CLOSE);

		return result;
	}
}

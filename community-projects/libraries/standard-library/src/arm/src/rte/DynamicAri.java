package rte;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class DynamicAri
{
	@Link("__aeabi_idiv")
	private static native int divide(int a, int b);

	@Link("__aeabi_ldivmod")
	private static native long divideLong(int lowA, int highA, int lowB, int highB);

	// The ARM EABI passes soft-float values as raw words in r0-r3.
	@Link("__aeabi_fadd")
	private static native int addFloat(int a, int b);

	@Link("__aeabi_fsub")
	private static native int subtractFloat(int a, int b);

	@Link("__aeabi_fmul")
	private static native int multiplyFloat(int a, int b);

	@Link("__aeabi_fdiv")
	private static native int divideFloat(int a, int b);

	@Link("__aeabi_dadd")
	private static native long addDouble(int lowA, int highA, int lowB, int highB);

	@Link("__aeabi_dsub")
	private static native long subtractDouble(int lowA, int highA, int lowB, int highB);

	@Link("__aeabi_dmul")
	private static native long multiplyDouble(int lowA, int highA, int lowB, int highB);

	@Link("__aeabi_ddiv")
	private static native long divideDouble(int lowA, int highA, int lowB, int highB);

	public static byte binByte(byte a, byte b, byte op)
	{
		return (byte) binInt(a, b, op);
	}

	public static short binShort(short a, short b, byte op)
	{
		return (short) binInt(a, b, op);
	}

	public static int binInt(int a, int b, byte op)
	{
		if (b == 0)
			throw new ArithmeticException("/ by zero");

		int quotient = divide(a, b);
		return op == '/' ? quotient : a - quotient * b;
	}

	public static long binLong(long a, long b, byte op)
	{
		if (b == 0)
			throw new ArithmeticException("/ by zero");

		long quotient = divideLong((int) a, (int) (a >>> 32), (int) b, (int) (b >>> 32));
		return op == '/' ? quotient : a - quotient * b;
	}

	public static int binFloat(int a, int b, byte op)
	{
		if (op == '+')
			return addFloat(a, b);
		if (op == '-')
			return subtractFloat(a, b);
		if (op == '*')
			return multiplyFloat(a, b);

		return divideFloat(a, b);
	}

	public static long binDouble(long a, long b, byte op)
	{
		int lowA = (int) a, highA = (int) (a >>> 32);
		int lowB = (int) b, highB = (int) (b >>> 32);

		if (op == '+')
			return addDouble(lowA, highA, lowB, highB);
		if (op == '-')
			return subtractDouble(lowA, highA, lowB, highB);
		if (op == '*')
			return multiplyDouble(lowA, highA, lowB, highB);

		return divideDouble(lowA, highA, lowB, highB);
	}

	public static int unaFloat(int value, byte op)
	{
		return value ^ 0x80000000;
	}

	public static long unaDouble(long value, byte op)
	{
		return value ^ 0x8000000000000000L;
	}
}

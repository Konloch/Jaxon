package java.lang;

import java.io.PrintStream;
import rte.WasmSystem;

public final class System
{
	public static final Out out = new Out(1);
	public static final Out err = new Out(2);

	private System()
	{
	}

	public static long currentTimeMillis()
	{
		return WasmSystem.currentTimeMillis();
	}

	public static long nanoTime()
	{
		return WasmSystem.nanoTime();
	}

	public static void arraycopy(Object src, int srcPos, Object dest, int destPos, int length)
	{
		if (src == null || dest == null)
			throw new NullPointerException();

		if (src instanceof byte[] && dest instanceof byte[])
			Arrays.copy((byte[]) src, srcPos, (byte[]) dest, destPos, length);
		else if (src instanceof int[] && dest instanceof int[])
			Arrays.copy((int[]) src, srcPos, (int[]) dest, destPos, length);
		else if (src instanceof char[] && dest instanceof char[])
			Arrays.copy((char[]) src, srcPos, (char[]) dest, destPos, length);
		else if (src instanceof short[] && dest instanceof short[])
			Arrays.copy((short[]) src, srcPos, (short[]) dest, destPos, length);
		else if (src instanceof long[] && dest instanceof long[])
			Arrays.copy((long[]) src, srcPos, (long[]) dest, destPos, length);
		else if (src instanceof float[] && dest instanceof float[])
			Arrays.copy((float[]) src, srcPos, (float[]) dest, destPos, length);
		else if (src instanceof double[] && dest instanceof double[])
			Arrays.copy((double[]) src, srcPos, (double[]) dest, destPos, length);
		else if (src instanceof boolean[] && dest instanceof boolean[])
			Arrays.copy((boolean[]) src, srcPos, (boolean[]) dest, destPos, length);
		else if (src instanceof Object[] && dest instanceof Object[])
			Arrays.copy((Object[]) src, srcPos, (Object[]) dest, destPos, length);
		else
			throw new ArrayStoreException();
	}

	public static class Out extends PrintStream
	{
		private Out(int stream)
		{
			super(stream);
		}
	}
}

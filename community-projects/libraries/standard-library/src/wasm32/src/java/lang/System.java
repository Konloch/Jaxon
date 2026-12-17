package java.lang;

import java.io.PrintStream;
import rte.WasmSystem;

/**
 * @author Konloch
 * @date 12/16/2026
 */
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

	public static int identityHashCode(Object value)
	{
		return value == null ? 0 : Object.identityHash(value);
	}

	public static String lineSeparator()
	{
		return "\n";
	}

	public static String getProperty(String key)
	{
		return getProperty(key, null);
	}

	public static String getProperty(String key, String defaultValue)
	{
		if (key == null)
			throw new NullPointerException();

		if (key.length() == 0)
			throw new IllegalArgumentException();

		if (key.equals("file.encoding"))
			return "UTF-8";
		if (key.equals("file.separator"))
			return "/";
		if (key.equals("path.separator"))
			return ":";
		if (key.equals("line.separator"))
			return lineSeparator();
		if (key.equals("os.name"))
			return "WebAssembly";
		if (key.equals("os.arch"))
			return MAGIC.ptrSize == 8 ? "wasm64" : "wasm32";

		return defaultValue;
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

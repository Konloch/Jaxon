package java.lang;

import java.io.InputStream;
import java.platform.Platform;

/**
 * Acts as the System implementation API to support cross-platform actions.
 *
 * @author Konloch
 * @author S. Frenz
 * @since 7/17/2024
 */
public final class System
{
	private System()
	{
	}

	public static void arraycopy(Object src, int srcPos, Object dest, int destPos, int length)
	{
		if (src == null || dest == null)
			throw new NullPointerException();

		if (!(src instanceof rte.SArray) || !(dest instanceof rte.SArray))
			throw new ArrayStoreException();

		rte.SArray source = (rte.SArray) src;
		rte.SArray target = (rte.SArray) dest;

		// A multidimensional primitive array contains references at its outer dimension.
		boolean primitive = source._r_dim == 1 && source._r_unitType == null;
		boolean targetPrimitive = target._r_dim == 1 && target._r_unitType == null;

		if (primitive != targetPrimitive || primitive && source._r_stdType != target._r_stdType)
			throw new ArrayStoreException();

		if (srcPos < 0 || destPos < 0 || length < 0 || srcPos > source.length - length || destPos > target.length - length)
			throw new ArrayIndexOutOfBoundsException();

		if (length == 0 || src == dest && srcPos == destPos)
			return;

		if (!primitive)
			Arrays.copy((Object[]) src, srcPos, (Object[]) dest, destPos, length);
		else if (src instanceof byte[])
			Arrays.copy((byte[]) src, srcPos, (byte[]) dest, destPos, length);
		else if (src instanceof int[])
			Arrays.copy((int[]) src, srcPos, (int[]) dest, destPos, length);
		else if (src instanceof char[])
			Arrays.copy((char[]) src, srcPos, (char[]) dest, destPos, length);
		else if (src instanceof short[])
			Arrays.copy((short[]) src, srcPos, (short[]) dest, destPos, length);
		else if (src instanceof long[])
			Arrays.copy((long[]) src, srcPos, (long[]) dest, destPos, length);
		else if (src instanceof float[])
			Arrays.copy((float[]) src, srcPos, (float[]) dest, destPos, length);
		else if (src instanceof double[])
			Arrays.copy((double[]) src, srcPos, (double[]) dest, destPos, length);
		else
			Arrays.copy((boolean[]) src, srcPos, (boolean[]) dest, destPos, length);
	}

	public static Out out = new Out();
	public static Out err = new Out(2);
	public static InputStream in = new java.io.StandardInputStream();

	public static String getenv(String name)
	{
		return Platform.environment().getenv(name);
	}

	public static long currentTimeMillis()
	{
		return Platform.clock().currentTimeMillis();
	}

	public static long nanoTime()
	{
		return Platform.clock().nanoTime();
	}

	public static void exit(int status)
	{
		Platform.exit(status);
	}

	public static class Out extends java.io.PrintStream
	{
		public Out()
		{
			super(1);
		}

		private Out(int stream)
		{
			super(stream);
		}
	}

	public static int identityHashCode(Object value)
	{
		return value == null ? 0 : Object.identityHash(value);
	}

	public static String lineSeparator()
	{
		return Platform.environment().lineSeparator();
	}

	public static String getProperty(String key)
	{
		if (key == null)
			throw new NullPointerException();

		if (key.length() == 0)
			throw new IllegalArgumentException("Empty property key");

		if (key.equals("file.encoding"))
			return "UTF-8";
		if (key.equals("file.separator"))
			return Platform.separator() == '\\' ? "\\" : "/";
		if (key.equals("path.separator"))
			return Platform.separator() == '\\' ? ";" : ":";
		if (key.equals("line.separator"))
			return lineSeparator();

		if (key.equals("os.name"))
		{
			String name = Platform.environment().platform();
			return name.equals("macOS") ? "Mac OS X" : name;
		}

		if (key.equals("os.arch"))
		{
			String arch = Platform.environment().architecture();
			return arch.equals("arm64") ? "aarch64" : arch;
		}

		if (key.equals("user.home"))
			return Platform.environment().userHome();
		if (key.equals("user.name"))
			return Platform.environment().userName();

		return null;
	}

	public static String getProperty(String key, String defaultValue)
	{
		String value = getProperty(key);
		return value == null ? defaultValue : value;
	}
}

package java.lang;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.platform.Console;
import java.platform.FileSystem;
import java.platform.Network;
import java.platform.Platform;

/**
 * Acts as the System implementation API to support cross-platform actions.
 *
 * @author Konloch
 * @author S. Frenz
 * @since 7/17/2024
 */
public abstract class System implements Console, FileSystem
{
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

	public static System _system; //avoid using _system directly, rather use the runtime APIs that call on it
	
	public static Out out = new Out();
	public static InputStream in = new java.io.StandardInputStream();

	public static String getenv(String name)
	{
		return Platform.process().getenv(name);
	}
	
	public final String platform;
	public final Network network;
	
	protected System(String platform)
	{
		this.platform = platform;
		network = null;
	}

	protected System(String platform, Network network)
	{
		this.platform = platform;
		this.network = network;
	}
	
	public abstract String[] getCommandLineArgs();

	public char separator()
	{
		return platform.equals("Windows") ? '\\' : '/';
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
		rte.DynamicRuntime.exit(status);
	}
	
	public abstract boolean isDirectory(String path);

	public abstract boolean isFile(String path);
	
	public abstract boolean doesExist(String path);
	
	public abstract boolean delete(String path);
	
	public abstract boolean createDirectory(String path);

	public abstract boolean createFile(String path) throws IOException;
	
	public abstract boolean rename(String oldPath, String newPath);
	
	public abstract long getSize(String path);
	
	public abstract String[] listDirectory(String path);
	
	public abstract InputStream read(String path) throws IOException;

	public abstract OutputStream openOutputStream(String path, boolean append) throws IOException;
	
	public abstract void write(String path, int offset, InputStream stream, boolean append) throws IOException;
	
	public abstract void print(int c);
	
	public static class Out
	{
		private char highSurrogate;

		private void flushSurrogate()
		{
			if (highSurrogate == 0)
				return;

			highSurrogate = 0;
			Platform.console().print('?');
		}

		public void printChar(int c)
		{
			flushSurrogate();
			Platform.console().print(c);
		}

		public void print(char c)
		{
			if (c < 128)
			{
				printChar(c);
				return;
			}

			// A surrogate pair can span two calls to print.
			if (c >= 0xD800 && c <= 0xDBFF)
			{
				flushSurrogate();
				highSurrogate = c;
				return;
			}

			int value = c;

			if (c >= 0xDC00 && c <= 0xDFFF)
			{
				if (highSurrogate == 0)
				{
					printChar('?');
					return;
				}

				value = 0x10000 + ((highSurrogate - 0xD800) << 10) + c - 0xDC00;
				highSurrogate = 0;
				printChar(0xF0 | (value >> 18));
				printChar(0x80 | ((value >> 12) & 63));
				printChar(0x80 | ((value >> 6) & 63));
			}
			else if (value < 0x800)
				printChar(0xC0 | (value >> 6));
			else
			{
				printChar(0xE0 | (value >> 12));
				printChar(0x80 | ((value >> 6) & 63));
			}

			printChar(0x80 | (value & 63));
		}
		
		public void print(int i)
		{
			if (i < 0)
				printChar(45);
			else
				i = -i;

			// Keep the value negative so Integer.MIN_VALUE fits.
			if (i <= -10)
				print(-(i / 10));

			printChar(48 - i % 10);
		}
		
		public void print(long value)
		{
			print(String.valueOf(value));
		}

		public void print(float value)
		{
			print(String.valueOf(value));
		}

		public void print(double value)
		{
			print(String.valueOf(value));
		}

		public void printHex(int i)
		{
			int v, p;
			
			for (p = 0; p < 8; p++)
			{
				v = (i >>> ((7 - p) << 2)) & 0xF;
				if (v < 10)
					printChar(48 + v); //'0'..'9'
				else
					printChar(55 + v); //'A'..'Z'
			}
		}
		
		public void printHexByte(int b)
		{
			int v, p;
			
			for (p = 0; p < 2; p++)
			{
				v = (b >>> ((1 - p) << 2)) & 0xF;
				
				if (v < 10)
					printChar(48 + v); //'0'..'9'
				else
					printChar(55 + v); //'A'..'Z'
			}
		}
		
		public void printHexLong(long l)
		{
			printHex((int) (l >>> 32));
			printHex((int) l);
		}
		
		public void printBZ(byte[] bzStr)
		{
			int i;
			
			for (i = 0; i < bzStr.length && bzStr[i] != 0; i++)
				printChar(bzStr[i]);
		}
		
		public void print(char[] value)
		{
			if (value == null)
				throw new NullPointerException();

			for (int i = 0; i < value.length; i++)
				print(value[i]);
		}

		public void print(String s)
		{
			if (s == null)
				s = "null";

			for (int i = 0; i < s.count; i++)
				print(s.value[i]);
		}
		
		public void print(Object value)
		{
			print(String.valueOf(value));
		}
		
		public void println()
		{
			printChar(10);
		}

		public void println(char c)
		{
			print(c);
			printChar(10);
		}
		
		public void println(int i)
		{
			print(i);
			printChar(10);
		}

		public void println(long value)
		{
			print(value);
			printChar(10);
		}

		public void println(float value)
		{
			print(value);
			printChar(10);
		}

		public void println(double value)
		{
			print(value);
			printChar(10);
		}

		public void println(char[] value)
		{
			print(value);
			printChar(10);
		}

		public void println(String s)
		{
			print(s);
			printChar(10);
		}
		
		public void println(Object value)
		{
			print(value);
			printChar(10);
		}
	}

	public static int identityHashCode(Object value)
	{
		return value == null ? 0 : Object.identityHash(value);
	}

	public static String lineSeparator()
	{
		return Platform.fileSystem().separator() == '\\' ? "\r\n" : "\n";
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
			return Platform.fileSystem().separator() == '\\' ? "\\" : "/";
		if (key.equals("path.separator"))
			return Platform.fileSystem().separator() == '\\' ? ";" : ":";
		if (key.equals("line.separator"))
			return lineSeparator();

		if (key.equals("os.name"))
		{
			String name = Platform.process().platform();
			return name.equals("macOS") ? "Mac OS X" : name;
		}

		if (key.equals("os.arch"))
		{
			String arch = Platform.process().architecture();
			return arch.equals("arm64") ? "aarch64" : arch;
		}

		if (key.equals("user.home"))
			return getenv(Platform.process().platform().equals("Windows") ? "USERPROFILE" : "HOME");
		if (key.equals("user.name"))
			return getenv(Platform.process().platform().equals("Windows") ? "USERNAME" : "USER");

		return null;
	}

	public static String getProperty(String key, String defaultValue)
	{
		String value = getProperty(key);
		return value == null ? defaultValue : value;
	}
}

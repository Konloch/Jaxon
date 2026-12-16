package sjc.output;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import sjc.backend.arm.ARM64;
import sjc.compbase.*;
import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

public abstract class SharedLibrary extends OutputFormat
{
	private static final int[] WINDOWS = {0x51, 0x52, 0x50, 0x51};
	private static final int[] SYSTEM_V = {0x57, 0x56, 0x52, 0x51, 0x50, 0x51};

	public static class Method
	{
		public Mthd method;
		Call calls;
		boolean runtime;
		int offset = -1;
		public int entry, length;
		Method next;
		public Method nextExport;
	}

	private static class Call
	{
		Method target;
		int offset;
		Call next;
	}

	private final HashMap<Mthd, Method> methods = new HashMap<>();
	private Method first;
	protected Method exports;
	private BinWriter writer;
	protected TextPrinter out;
	protected String name;
	protected boolean amd64, arm64;
	protected int count;
	private Context context;
	private int size;

	public String filename()
	{
		return this instanceof WinDLL ? "OUT_WIN.DLL" : "OUT_LIB";
	}

	public boolean setParameter(String value, TextPrinter out)
	{
		return false;
	}

	public boolean checkParameter(OsIO io, TextPrinter out)
	{
		writer = io.getNewBinWriter();
		this.out = out;
		return true;
	}

	private Method method(Mthd mthd)
	{
		Method result = methods.get(mthd);

		if (result == null)
		{
			result = new Method();
			result.method = mthd;
			methods.put(mthd, result);
		}

		return result;
	}

	public void requiresRuntime(Mthd mthd)
	{
		method(mthd).runtime = true;
	}

	public void call(Mthd from, Mthd to, int offset)
	{
		Method caller = method(from);
		Call call = new Call();
		call.target = method(to);
		call.offset = offset;
		call.next = caller.calls;
		caller.calls = call;
	}

	public boolean exports(Context ctx, UnitList units, String library)
	{
		context = ctx;
		name = library == null ? "build.dll" : library;
		arm64 = ctx.arch instanceof ARM64;
		amd64 = !arm64 && ctx.arch.relocBytes == 8;

		for (int i = 0; i < name.length(); i++)
		{
			if (name.charAt(i) > 127)
			{
				out.println("Library filename must be ASCII");
				return false;
			}
		}

		for (UnitList entry = units; entry != null; entry = entry.next)
		{
			Unit unit = entry.unit;

			for (Mthd m = unit.mthds; m != null; m = m.nextMthd)
			{
				if ((m.marker & Marks.K_EXPORT) == 0)
					continue;

				if (!add(m))
					return false;

				unit.modifier |= Modifier.MA_ACCSSD;
				m.modifier |= Modifier.MA_ACCSSD | Modifier.M_NDCODE;
				m.marker |= Marks.K_NINL;
			}
		}

		if (count == 0)
		{
			out.println("Library requires at least one @Export public static method");
			return false;
		}

		return true;
	}

	private boolean integer(TypeRef type)
	{
		return type.arrDim == 0 && (type.baseType == StdTypes.T_INT || type.baseType == StdTypes.T_LONG);
	}

	private boolean error(Mthd m, String message)
	{
		out.print(message);
		m.printNamePar(out);
		out.println();
		return false;
	}

	private boolean add(Mthd m)
	{
		int required = Modifier.M_PUB | Modifier.M_STAT;

		if ((m.modifier & required) != required || (m.modifier & (Modifier.M_NAT | Modifier.M_ABSTR | Modifier.M_SYNC)) != 0 ||
				(m.marker & (Marks.K_INTR | Marks.K_NTCB | Marks.K_FINL)) != 0 || m.retType == null || Generics.genericSignature(m))
			return error(m, "Expected a concrete public static @Export method: ");

		if (!integer(m.retType) && m.retType.baseType != StdTypes.T_VOID)
			return error(m, "Library result must be int, long or void: ");

		for (Param p = m.param; p != null; p = p.nextParam)
			if (!integer(p.type))
				return error(m, "Library arguments must be int or long: ");

		for (int i = 0; i < m.name.length(); i++)
			if (m.name.charAt(i) > 127)
				return error(m, "Library export names must be ASCII: ");

		if (count >= 65535)
			return error(m, "Too many library exports: ");

		// Keep the exported symbols in name order for all three formats.
		Method previous = null, next = exports;
		while (next != null && next.method.name.compareTo(m.name) < 0)
		{
			previous = next;
			next = next.nextExport;
		}

		if (next != null && next.method.name.equals(m.name))
			return error(m, "Duplicate library export: ");

		Method current = method(m);
		current.nextExport = next;

		if (previous == null)
			exports = current;
		else
			previous.nextExport = current;

		count++;
		return true;
	}

	private boolean link(Method current)
	{
		if (current.offset >= 0)
			return true;

		Mthd m = current.method;

		if (current.runtime || m.outputLocation == null || m.codeSize <= 0 ||
				(m.modifier & (Modifier.M_STAT | Modifier.M_SYNC)) != Modifier.M_STAT)
			return error(m, "Library code requires the application runtime in ");

		current.offset = size;
		size += m.codeSize;
		current.next = first;
		first = current;

		for (Call call = current.calls; call != null; call = call.next)
			if (!link(call.target))
				return false;

		return true;
	}

	protected abstract byte[] encode(ByteBuffer code);

	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int length)
	{
		if (exports == null || compressed != null)
			return false;

		int bridges = 0;
		for (Method export = exports; export != null; export = export.nextExport)
		{
			if (!link(export))
				return false;

			bridges += 32 + export.method.parSize / context.arch.relocBytes * 8;
		}

		ByteBuffer file = ByteBuffer.allocate(size + bridges).order(ByteOrder.LITTLE_ENDIAN);
		for (Method current = first; current != null; current = current.next)
		{
			Mthd m = current.method;
			int source = image.getAddrAsInt(m.outputLocation, context.codeStart) - image.baseAddress;
			file.position(current.offset);
			file.put(image.memBlock, source, m.codeSize);

			for (Call call = current.calls; call != null; call = call.next)
			{
				int address = current.offset + call.offset;
				if (arm64)
					file.putInt(address, 0x94000000 | ((call.target.offset - address) >> 2 & 0x03FFFFFF));
				else
					file.putInt(address, call.target.offset - address - 4);
			}
		}

		file.position(size);
		for (Method export = exports; export != null; export = export.nextExport)
		{
			export.entry = file.position();

			if (arm64)
				armBridge(file, export);
			else
				bridge(file, export);

			export.length = file.position() - export.entry;
		}

		byte[] library = encode(file);

		if (library == null || !writer.open(filename()))
			return false;

		try
		{
			return writer.write(library, 0, library.length);
		}
		finally
		{
			writer.close();
		}
	}

	private void armBridge(ByteBuffer file, Method export)
	{
		file.putInt(0xA9BF7BFD).putInt(0x910003FD); //save frame and link, establish x29
		file.putInt(0xA9BF53F3); //save x19 and x20

		// Darwin packs spilled arguments at their natural alignment. SJC uses 16-byte slots.
		int index = 0, offset = 16;
		for (Param p = export.method.param; p != null; p = p.nextParam)
		{
			int reg = index++;

			if (reg >= 8)
			{
				boolean wide = p.type.baseType == StdTypes.T_LONG;
				int width = wide ? 8 : 4;
				offset = (offset + width - 1) & -width;
				file.putInt((wide ? 0xF94003A9 : 0xB94003A9) | offset / width << 10);
				offset += width;
				reg = 9;
			}

			file.putInt(0xF81F0FE0 | reg); //str Xt,[sp,#-16]!
		}

		file.putInt(0x94000000 | ((export.offset - file.position()) >> 2 & 0x03FFFFFF));
		file.putInt(0xA8C153F3).putInt(0xA8C17BFD).putInt(0xD65F03C0);
	}

	private void bridge(ByteBuffer file, Method export)
	{
		file.put((byte) 0x53).put((byte) 0x56).put((byte) 0x57); //save bx, si and di

		if (amd64)
		{
			for (int i = 4; i <= 7; i++)
				file.put((byte) 0x41).put((byte) (0x50 + i)); //r12-r15

			// Save the native argument registers on the Java stack, left to right.
			boolean windows = this instanceof WinDLL;
			int[] registers = windows ? WINDOWS : SYSTEM_V;
			int stack = windows ? 40 : 8;
			for (int i = 0; i < export.method.parCnt; i++)
			{
				if (i >= registers.length)
					push(file, 56 + stack + (i - registers.length) * 8 + i * 8);
				else
				{
					if (i >= registers.length - 2)
						file.put((byte) 0x41);

					file.put((byte) registers[i]);
				}
			}
		}
		else
		{
			// Copy cdecl arguments and leave the caller's original stack intact.
			int offset = 16;
			for (Param p = export.method.param; p != null; p = p.nextParam)
			{
				if (p.type.baseType == StdTypes.T_LONG)
				{
					push(file, offset + 4);
					push(file, offset + 4);
					offset += 16;
				}
				else
				{
					push(file, offset);
					offset += 8;
				}
			}
		}

		file.put((byte) 0xE8);
		file.putInt(export.offset - file.position() - 4);

		if (amd64)
			for (int i = 7; i >= 4; i--)
				file.put((byte) 0x41).put((byte) (0x58 + i));

		file.put((byte) 0x5F).put((byte) 0x5E).put((byte) 0x5B).put((byte) 0xC3);
	}

	private void push(ByteBuffer file, int offset)
	{
		file.put((byte) 0xFF).put((byte) 0xB4).put((byte) 0x24).putInt(offset);
	}

	protected void string(ByteBuffer file, String value)
	{
		for (int i = 0; i < value.length(); i++)
			file.put((byte) value.charAt(i));

		file.put((byte) 0);
	}
}

package sjc.output;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import sjc.compbase.*;
import sjc.memory.ImageContainer;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class ARMObject extends OutputFormat
{
	public static final int BASE = 0x100000;
	private static final String NAMES = "\0.ewram.jaxon\0.rel.ewram.jaxon\0.data.jaxon\0.rel.data.jaxon\0.symtab\0.strtab\0main\0";
	private final boolean gba;
	private final boolean split;
	private final String names;
	private final int[] references;
	private String[] symbols = new String[16];
	private int count;
	public byte[] data;

	public ARMObject(boolean nds, int size)
	{
		this(size, nds ? "nds" : "gba");
	}

	public ARMObject(int size, String target)
	{
		gba = target.equals("gba");
		split = gba || target.equals("3ds") || target.equals("vita");
		names = split ? NAMES + ".text.jaxon\0.rel.text.jaxon\0" : NAMES;
		references = new int[size / 4];
	}

	private static boolean integer(TypeRef type)
	{
		return type.arrDim == 0 && (type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_INT || type.baseType == StdTypes.T_BOOL);
	}

	public static boolean valid(Mthd method)
	{
		if (method.parSize > 16 || (method.modifier & Modifier.M_SYNC) != 0)
			return false;

		TypeRef result = method.retType;
		if (result.arrDim != 0 || result.baseType != StdTypes.T_VOID && result.baseType != StdTypes.T_LONG && !integer(result))
			return false;

		for (Param p = method.param; p != null; p = p.nextParam)
			if (p.varargs || !integer(p.type))
				return false;

		for (int i = 0; i < method.linkSymbol.length(); i++)
		{
			char c = method.linkSymbol.charAt(i);
			if (c <= 32 || c >= 127)
				return false;
		}

		return !method.linkSymbol.equals("main");
	}

	public void reference(int address, boolean present)
	{
		references[(address - BASE) >> 2] = present ? 1 : 0;
	}

	public void external(int address, String symbol)
	{
		int index = 0;
		while (index < count && !symbols[index].equals(symbol))
			index++;

		if (index == count)
		{
			if (count == symbols.length)
			{
				String[] grown = new String[count * 2];
				for (int i = 0; i < count; i++)
					grown[i] = symbols[i];

				symbols = grown;
			}

			symbols[count++] = symbol;
		}

		references[(address - BASE) >> 2] = index + (split ? 4 : 3);
	}

	@Override
	public boolean setParameter(String parameter, TextPrinter out)
	{
		return false;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter out)
	{
		return true;
	}

	private void section(ByteBuffer file, String name, int type, int flags, int offset, int size, int link, int info, int entry)
	{
		file.putInt(names.indexOf(name)).putInt(type).putInt(flags).putInt(0).putInt(offset);
		file.putInt(size).putInt(link).putInt(info).putInt(type == 3 ? 1 : 4).putInt(entry);
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || image.baseAddress != BASE || image.memBlockLen > references.length * 4)
			return false;

		int code = split ? image.codeImageOffset : 0;
		if (split && (code <= 0 || code >= image.memBlockLen || (code & 3) != 0))
			return false;

		int relocations = 0, dataRelocations = 0;
		for (int i = 0; i * 4 < image.memBlockLen; i++)
		{
			if (references[i] != 0)
			{
				relocations++;
				if (i * 4 < code)
					dataRelocations++;
			}
		}

		int length = names.length();
		for (int i = 0; i < count; i++)
			length += symbols[i].length() + 1;

		int text = split ? 2 : 1, main = text + 1, symtab = split ? 5 : 3;
		int start = 52, entry = (image.memBlockLen + 3) & -4;
		int rel = start + entry + 20, table = rel + relocations * 8;
		int strings = table + (count + main + 1) * 16, sections = (strings + length + 3) & -4;
		ByteBuffer file = ByteBuffer.allocate(sections + (symtab + 2) * 40).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0x464C457F).putInt(0x010101);
		file.position(16);
		file.putInt(0x00280001).putInt(1).putInt(0).putInt(0).putInt(sections).putInt(0x05000000);
		file.putInt(52).putInt(40 << 16).putInt((symtab + 1) << 16 | (symtab + 2));
		file.put(image.memBlock, 0, image.memBlockLen);

		// Keep main with the Java methods so its branch remains PC-relative.
		file.position(start + entry);
		file.putInt(0xE92D5FF0); //push {r4-r12, lr}
		int distance = image.startCode - BASE - entry - 12;
		if ((distance & 3) != 0 || distance < -0x02000000 || distance >= 0x02000000)
			return false;
		file.putInt(0xEB000000 | (distance >> 2 & 0xFFFFFF));
		file.putInt(0xE3A00000); //mov r0, #0
		file.putInt(0xE8BD5FF0); //pop {r4-r12, lr}
		file.putInt(0xE12FFF1E); //bx lr

		for (int offset = 0; offset < image.memBlockLen; offset += 4)
		{
			int symbol = references[offset >> 2];
			if (symbol == 0)
				continue;

			if (symbol == 1)
			{
				// With -l, method references follow their type word. The last data object can end exactly at code.
				int value = (int) file.getLong(start + offset) - BASE;
				if (split && value > code)
				{
					symbol = text;
					value -= code;
				}

				file.putInt(start + offset, value);
			}

			file.putInt(offset < code ? offset : offset - code).putInt(symbol << 8 | 2); //R_ARM_ABS32
		}

		file.position(table + 16);
		file.putInt(0).putInt(0).putInt(0).putInt(0x10003);

		if (split)
			file.putInt(0).putInt(0).putInt(0).putInt(0x20003);

		file.putInt(names.indexOf("main")).putInt(entry - code).putInt(20).putInt(text << 16 | 0x12);

		int name = names.length();
		for (int i = 0; i < count; i++)
		{
			file.putInt(name).putInt(0).putInt(0).putInt(0x10);
			name += symbols[i].length() + 1;
		}

		for (int i = 0; i < names.length(); i++)
			file.put((byte) names.charAt(i));

		for (int i = 0; i < count; i++)
		{
			String symbol = symbols[i];
			for (int j = 0; j < symbol.length(); j++)
				file.put((byte) symbol.charAt(j));

			file.put((byte) 0);
		}

		file.position(sections + 40);

		if (split)
		{
			int relCode = rel + dataRelocations * 8;
			// Execute GBA methods from cartridge ROM and leave EWRAM for data and the heap.
			section(file, gba ? ".ewram.jaxon" : ".data.jaxon", 1, 3, start, code, 0, 0, 0);
			section(file, ".text.jaxon", 1, 6, start + code, rel - start - code, 0, 0, 0);
			section(file, gba ? ".rel.ewram.jaxon" : ".rel.data.jaxon", 9, 0, rel, relCode - rel, symtab, 1, 8);
			section(file, ".rel.text.jaxon", 9, 0, relCode, table - relCode, symtab, 2, 8);
		}
		else
		{
			section(file, ".data.jaxon", 1, 7, start, rel - start, 0, 0, 0);
			section(file, ".rel.data.jaxon", 9, 0, rel, table - rel, symtab, 1, 8);
		}

		section(file, ".symtab", 2, 0, table, strings - table, symtab + 1, main, 16);
		section(file, ".strtab", 3, 0, strings, length, 0, 0, 0);
		data = file.array();
		return true;
	}
}

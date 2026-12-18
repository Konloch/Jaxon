package sjc.output;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import sjc.compbase.*;
import sjc.memory.ImageContainer;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * Big-endian PowerPC ELF object for the GameCube, Wii and Wii U SDKs.
 *
 * @author Konloch
 * @date 12/18/2026
 */
public class PPCObject extends OutputFormat
{
	public static final int BASE = 0x100000;
	private static final int ADDR32 = 1, ADDR16_LO = 4, ADDR16_HI = 5, REL24 = 10;
	private static final int IMAGE = 1, ENTRY_SIZE = 56;
	private static final String NAMES = "\0.data.jaxon\0.rela.data.jaxon\0.symtab\0.strtab\0main\0";
	private final boolean split;
	private final String names;
	private final int text, main;
	private final int[] references;
	private String[] symbols = new String[16];
	private int count;
	public byte[] data;

	public PPCObject(int size)
	{
		this(size, false);
	}

	public PPCObject(int size, boolean wiiu)
	{
		split = wiiu;
		names = split ? NAMES + ".text.jaxon\0.rela.text.jaxon\0" : NAMES;
		text = split ? 2 : IMAGE;
		main = text + 1;
		references = new int[size / 4];
	}

	private static boolean integer(TypeRef type)
	{
		return type.arrDim == 0 && (type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_INT || type.baseType == StdTypes.T_BOOL);
	}

	public static boolean valid(Mthd method)
	{
		if (method.parSize > 32 || (method.modifier & Modifier.M_SYNC) != 0 || method.retType.arrDim != 0)
			return false;

		int result = method.retType.baseType;
		if (result != StdTypes.T_VOID && result != StdTypes.T_LONG && !integer(method.retType))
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

		return method.linkSymbol.length() != 0 && !method.linkSymbol.equals("main");
	}

	public void reference(int address, boolean present)
	{
		references[(address - BASE) >> 2] = present ? IMAGE : 0;
	}

	public void constant(int address, int value)
	{
		// Negative entries hold the image address loaded by a lis/ori pair.
		references[(address - BASE) >> 2] = ~value;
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

		references[(address - BASE) >> 2] = main + 1 + index;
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

	private void relocation(ByteBuffer file, int offset, int type, int symbol, int addend)
	{
		file.putInt(offset).putInt(symbol << 8 | type).putInt(addend);
	}

	private void address(ByteBuffer file, int offset, int value, int code)
	{
		int symbol = IMAGE;
		if (split && value > code)
		{
			symbol = text;
			value -= code;
		}

		// In big-endian instructions the immediate occupies the second halfword.
		relocation(file, offset + 2, ADDR16_HI, symbol, value);
		relocation(file, offset + 6, ADDR16_LO, symbol, value);
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || image.baseAddress != BASE || image.memBlockLen > references.length * 4 ||
				image.startCode < BASE || image.startCode >= BASE + image.memBlockLen)
			return false;

		int code = split ? image.codeImageOffset : 0;
		if (split && (code <= 0 || code >= image.memBlockLen || (code & 3) != 0 || image.startCode < BASE + code))
			return false;

		int relocations = 2, dataRelocations = 0;
		for (int i = 0; i * 4 < image.memBlockLen; i++)
		{
			if (references[i] == 0)
				continue;

			int entries = references[i] < 0 ? 2 : 1;
			relocations += entries;
			if (i * 4 < code)
				dataRelocations += entries;
		}

		int length = names.length();
		for (int i = 0; i < count; i++)
			length += symbols[i].length() + 1;

		int symtab = split ? 5 : 3;
		int start = 52, entry = (image.memBlockLen + 3) & -4;
		int rel = start + entry + ENTRY_SIZE, table = rel + relocations * 12;
		int strings = table + (count + main + 1) * 16, sections = (strings + length + 3) & -4;
		ByteBuffer file = ByteBuffer.allocate(sections + (symtab + 2) * 40).order(ByteOrder.BIG_ENDIAN);
		file.putInt(0x7F454C46).putInt(0x01020100);
		file.position(16);
		file.putInt(0x00010014).putInt(1).putInt(0).putInt(0).putInt(sections).putInt(0);
		file.putInt(52 << 16).putInt(40).putInt((symtab + 2) << 16 | (symtab + 1));
		file.put(image.memBlock, 0, image.memBlockLen);

		// Preserve the SDK's link register and nonvolatile Java registers.
		file.position(start + entry);
		file.putInt(0x9421FFE0); //stwu r1,-32(r1)
		file.putInt(0x7C0802A6); //mflr r0
		file.putInt(0x90010024); //stw r0,36(r1)
		file.putInt(0xBF810010); //stmw r28,16(r1)
		file.putInt(0x3FC00000); //lis r30,startUnit@h
		file.putInt(0x63DE0000); //ori r30,r30,startUnit@l
		file.putInt(0x3BE00000); //li r31,0
		int distance = image.startCode - BASE - entry - 28;
		if ((distance & 3) != 0 || distance < -0x02000000 || distance >= 0x02000000)
			return false;
		file.putInt(0x48000001 | (distance & 0x03FFFFFC));
		file.putInt(0x38600000); //li r3,0
		file.putInt(0xBB810010); //lmw r28,16(r1)
		file.putInt(0x80010024); //lwz r0,36(r1)
		file.putInt(0x7C0803A6); //mtlr r0
		file.putInt(0x38210020); //addi r1,r1,32
		file.putInt(0x4E800020); //blr

		for (int offset = 0; offset < image.memBlockLen; offset += 4)
		{
			int symbol = references[offset >> 2];
			if (symbol == 0)
				continue;

			int position = offset < code ? offset : offset - code;
			if (symbol == IMAGE)
			{
				// A zero-sized data object can end at code. Method pointers follow their type word.
				int value = (int) (file.getLong(start + offset) >>> 32) - BASE;
				if (split && value > code)
				{
					symbol = text;
					value -= code;
				}

				file.putInt(start + offset, 0);
				relocation(file, position, ADDR32, symbol, value);
			}
			else if (symbol < 0)
				address(file, position, ~symbol - BASE, code);
			else
				relocation(file, position, REL24, symbol, 0);
		}

		address(file, entry - code + 16, image.startUnit - BASE, code);
		file.position(table + 16);
		file.putInt(0).putInt(0).putInt(0).putInt(0x03000001);

		if (split)
			file.putInt(0).putInt(0).putInt(0).putInt(0x03000002);

		file.putInt(names.indexOf("main")).putInt(entry - code).putInt(ENTRY_SIZE).putInt(0x12000000 | text);

		int name = names.length();
		for (int i = 0; i < count; i++)
		{
			file.putInt(name).putInt(0).putInt(0).putInt(0x10000000);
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
			int relCode = rel + dataRelocations * 12;
			section(file, ".data.jaxon", 1, 3, start, code, 0, 0, 0);
			section(file, ".text.jaxon", 1, 6, start + code, rel - start - code, 0, 0, 0);
			section(file, ".rela.data.jaxon", 4, 0x40, rel, relCode - rel, symtab, IMAGE, 12);
			section(file, ".rela.text.jaxon", 4, 0x40, relCode, table - relCode, symtab, text, 12);
		}
		else
		{
			section(file, ".data.jaxon", 1, 7, start, rel - start, 0, 0, 0);
			section(file, ".rela.data.jaxon", 4, 0x40, rel, table - rel, symtab, IMAGE, 12);
		}

		section(file, ".symtab", 2, 0, table, strings - table, symtab + 1, main, 16);
		section(file, ".strtab", 3, 0, strings, length, 0, 0, 0);
		data = file.array();
		return true;
	}
}

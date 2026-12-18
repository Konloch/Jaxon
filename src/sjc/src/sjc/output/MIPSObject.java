package sjc.output;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import sjc.compbase.*;
import sjc.memory.ImageContainer;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * MIPS ELF32 with a relocatable Java image and native main.
 *
 * @author Konloch
 * @date 12/18/2026
 */
public class MIPSObject extends OutputFormat
{
	public static final int BASE = 0x100000;
	private static final int ABS32 = 2, HI16 = 5, LO16 = 6, IMAGE = 1;
	private static final int[] SAVED = {16, 17, 18, 19, 20, 21, 22, 23, 28, 30, 31};
	private static final String NAMES = "\0.data.jaxon\0.rel.data.jaxon\0.symtab\0.strtab\0.MIPS.abiflags\0main\0";
	private static final String PSP = ".rodata.sceModuleInfo\0.rel.rodata.sceModuleInfo\0module_info\0_gp\0"
			+ "__lib_ent_top\0__lib_ent_bottom\0__lib_stub_top\0__lib_stub_bottom\0";
	private final boolean n64, psp, ps2;
	private final int[] references;
	private String[] symbols = new String[16];
	private int count;
	public byte[] data;

	public MIPSObject(int size, String target)
	{
		n64 = target.equals("n64");
		psp = target.equals("psp");
		ps2 = target.equals("ps2");
		references = new int[size / 4];
	}

	private boolean integer(TypeRef type)
	{
		return type.arrDim == 0 && (type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_INT ||
				type.baseType == StdTypes.T_BOOL || (n64 || ps2) && type.baseType == StdTypes.T_LONG);
	}

	public boolean valid(Mthd method)
	{
		if ((method.modifier & Modifier.M_SYNC) != 0 || method.retType.baseType != StdTypes.T_VOID && !integer(method.retType))
			return false;

		int args = 0;
		for (Param p = method.param; p != null; p = p.nextParam)
			if (++args > 8 || p.varargs || !integer(p.type))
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

		references[(address - BASE) >> 2] = index + 3;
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

	private void section(ByteBuffer file, String names, String name, int type, int flags, int offset, int size, int link, int info, int align, int entry)
	{
		file.putInt(names.indexOf(name)).putInt(type).putInt(flags).putInt(0).putInt(offset);
		file.putInt(size).putInt(link).putInt(info).putInt(align).putInt(entry);
	}

	private void symbol(ByteBuffer file, int name, int info, int section, int value, int size)
	{
		file.putInt(name).putInt(value).putInt(size).put((byte) info).put((byte) 0).putShort((short) section);
	}

	private void pair(ByteBuffer file, int offset, int symbol)
	{
		file.putInt(offset).putInt(symbol << 8 | HI16);
		if (ps2)
			file.putInt(0);

		file.putInt(offset + 4).putInt(symbol << 8 | LO16);
		if (ps2)
			file.putInt(0);
	}

	private int flags()
	{
		if (n64)
			return 0x20002001; //MIPS III, o64

		if (psp)
			return 0x10A23001; //Allegrex, EABI32

		if (ps2)
			return 0x20920025; //R5900, n32

		return 0x00001001; //MIPS I, o32
	}

	private void abiFlags(ByteBuffer file)
	{
		// Match the SDK's ISA revision, register widths and floating-point ABI.
		if (n64)
			file.putInt(0x00000300).putInt(0x02020001);
		else if (psp)
			file.putInt(0x00020000).putInt(0x02000101);
		else if (ps2)
			file.putInt(0x00030000).putInt(0x02000202);
		else
			file.putInt(0x00010000).putInt(0x03000001);

		file.putInt(ps2 ? 6 : 0).putInt(0).putInt(n64 || ps2 ? 1 : 0).putInt(0);
	}

	private void address(ByteBuffer file, int reg, int offset)
	{
		file.putInt(0x3C000000 | reg << 16 | offset >>> 16); //lui
		file.putInt(0x34000000 | reg << 21 | reg << 16 | offset & 0xFFFF); //ori
		file.putInt(0x02E00021 | reg << 16 | reg << 11); //addu reg,s7,reg
	}

	private void entry(ByteBuffer file, ImageContainer image)
	{
		// Preserve the full register width of each processor, including the R5900's upper lanes.
		int word = ps2 ? 16 : n64 ? 8 : 4, frame = 12 * word;
		int store = ps2 ? 0x7FA00000 : n64 ? 0xFFA00000 : 0xAFA00000;
		int load = ps2 ? 0x7BA00000 : n64 ? 0xDFA00000 : 0x8FA00000;
		file.putInt(0x27BD0000 | -frame & 0xFFFF); //addiu sp,sp,-frame
		for (int i = 0; i < SAVED.length; i++)
			file.putInt(store | SAVED[i] << 16 | i * word);

		file.putInt(0x3C170000); //lui s7,%hi(image)
		file.putInt(0x26F70000); //addiu s7,s7,%lo(image)
		address(file, 16, image.startUnit - BASE);
		file.putInt(0x00008821); //move s1,zero
		address(file, 25, image.startCode - BASE);
		file.putInt(0x0320F809).putInt(0); //jalr t9

		for (int i = 0; i < SAVED.length; i++)
			file.putInt(load | SAVED[i] << 16 | i * word);

		file.putInt(0x00001021); //move v0,zero
		file.putInt(0x03E00008); //jr ra
		file.putInt(0x27BD0000 | frame); //addiu sp,sp,frame
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || image.baseAddress != BASE || image.memBlockLen > references.length * 4 ||
				image.startCode < BASE || image.startCode >= BASE + image.memBlockLen || (image.startCode & 3) != 0)
			return false;

		int relocations = 2;
		for (int i = 0; i * 4 < image.memBlockLen; i++)
			if (references[i] != 0)
				relocations += references[i] == IMAGE ? 1 : 2;

		String names = psp ? NAMES + PSP : ps2 ? NAMES + ".rela.data.jaxon\0" : NAMES;
		int length = names.length();
		for (int i = 0; i < count; i++)
			length += symbols[i].length() + 1;

		int start = 64, entry = (image.memBlockLen + 3) & -4;
		int code = (15 + 2 * SAVED.length) * 4;
		int rel = start + entry + code, end = rel + relocations * (ps2 ? 12 : 8);
		int module = (end + 15) & -16;
		int abi = psp ? module + 96 : module;
		int table = abi + 24;
		int strings = table + (count + (psp ? 9 : 3)) * 16;
		int sections = (strings + length + 3) & -4, total = psp ? 8 : 6;
		ByteBuffer file = ByteBuffer.allocate(sections + total * 40).order(n64 ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
		file.putInt(n64 ? 0x7F454C46 : 0x464C457F).putInt(n64 ? 0x01020100 : 0x010101);
		file.position(16);
		file.putShort((short) 1).putShort((short) 8).putInt(1).putInt(0).putInt(0).putInt(sections);
		file.putInt(flags());
		file.putShort((short) 52).putShort((short) 0).putShort((short) 0).putShort((short) 40);
		file.putShort((short) total).putShort((short) 4);

		file.position(start);
		file.put(image.memBlock, 0, image.memBlockLen);
		file.position(start + entry);
		entry(file, image);

		for (int offset = 0; offset < image.memBlockLen; offset += 4)
		{
			int symbol = references[offset >> 2];
			if (symbol == 0)
				continue;

			if (symbol == IMAGE)
			{
				long value = file.getLong(start + offset);
				int addend = (int) (n64 ? value >>> 32 : value) - BASE;
				file.putInt(start + offset, ps2 ? 0 : addend);
				file.putInt(offset).putInt(IMAGE << 8 | ABS32);
				if (ps2)
					file.putInt(addend);
			}
			else
				pair(file, offset, symbol);
		}

		pair(file, entry + (1 + SAVED.length) * 4, IMAGE);

		if (psp)
		{
			// SceModuleInfo for a user module, followed by its five pointer relocations.
			file.position(module);
			file.putInt(0x01000000);
			String title = "Jaxon";
			for (int i = 0; i < title.length(); i++)
				file.put((byte) title.charAt(i));

			file.position(module + 52);
			for (int i = 0; i < 5; i++)
				file.putInt(32 + i * 4).putInt((count + 4 + i) << 8 | ABS32);
		}

		file.position(abi);
		abiFlags(file);

		file.position(table + 16);
		symbol(file, 0, 3, IMAGE, 0, 0);
		symbol(file, names.indexOf("main"), 0x12, IMAGE, entry, code);

		int name = names.length();
		for (int i = 0; i < count; i++)
		{
			symbol(file, name, 0x10, 0, 0, 0);
			name += symbols[i].length() + 1;
		}

		if (psp)
		{
			symbol(file, names.indexOf("module_info"), 0x11, 5, 0, 52);
			symbol(file, names.indexOf("_gp"), 0x10, 0, 0, 0);
			symbol(file, names.indexOf("__lib_ent_top"), 0x10, 0, 0, 0);
			symbol(file, names.indexOf("__lib_ent_bottom"), 0x10, 0, 0, 0);
			symbol(file, names.indexOf("__lib_stub_top"), 0x10, 0, 0, 0);
			symbol(file, names.indexOf("__lib_stub_bottom"), 0x10, 0, 0, 0);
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
		section(file, names, ".data.jaxon", 1, 7, start, rel - start, 0, 0, 16, 0);

		if (ps2)
			section(file, names, ".rela.data.jaxon", 4, 0, rel, end - rel, 3, IMAGE, 4, 12);
		else
			section(file, names, ".rel.data.jaxon", 9, 0, rel, end - rel, 3, IMAGE, 4, 8);

		section(file, names, ".symtab", 2, 0, table, strings - table, 4, 2, 4, 16);
		section(file, names, ".strtab", 3, 0, strings, length, 0, 0, 1, 0);

		if (psp)
		{
			section(file, names, ".rodata.sceModuleInfo", 1, 2, module, 52, 0, 0, 16, 0);
			section(file, names, ".rel.rodata.sceModuleInfo", 9, 0, module + 52, 40, 3, 5, 4, 8);
		}

		section(file, names, ".MIPS.abiflags", 0x7000002A, 2, abi, 24, 0, 0, 8, 24);
		data = file.array();
		return true;
	}
}

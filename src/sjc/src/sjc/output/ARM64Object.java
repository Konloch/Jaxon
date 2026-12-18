package sjc.output;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import sjc.backend.ImageReferences;
import sjc.compbase.*;
import sjc.memory.ImageContainer;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * AArch64 ELF relocatable object with a native main and static SDK imports.
 *
 * @author Konloch
 * @date 12/18/2026
 */
public class ARM64Object extends OutputFormat
{
	public static final int BASE = 0x100000;
	private static final int ABS64 = 257, ADR_PREL_PG_HI21 = 275, ADD_ABS_LO12_NC = 277, CALL26 = 283;
	private static final int TEXT = 1, DATA = 2, MAIN = 3;
	private static final String NAMES = "\0.text.jaxon\0.data.jaxon\0.rela.text.jaxon\0.rela.data.jaxon\0.symtab\0.strtab\0main\0";
	private String[] symbols = new String[16];
	private int count, relocations;
	private Fixup first, last;
	private Block blocks, tail;
	private int methodEnd, dataSize;
	private ImageReferences arch;
	public byte[] data;

	private static class Fixup
	{
		int address, target, symbol;
		Fixup next;
	}

	private static class Block
	{
		int start, end, offset;
		Block next;
	}

	// SJC emits interface maps between method bodies. Pack all non-code bytes
	// into writable data so the loader never needs to patch executable pages.
	private void appendData(int end)
	{
		if (methodEnd >= end)
			return;

		Block block = new Block();
		block.start = methodEnd;
		block.end = end;
		block.offset = ((dataSize + 7) & -8) + (methodEnd & 7);

		if (tail == null)
			blocks = block;
		else
			tail.next = block;

		tail = block;
		dataSize = block.offset + end - methodEnd;
	}

	public void method(ImageReferences arch, int address, int size)
	{
		this.arch = arch;
		appendData(address - BASE);
		methodEnd = address - BASE + size;
	}

	private int dataOffset(int address)
	{
		for (Block block = blocks; block != null && block.start <= address; block = block.next)
			if (address < block.end)
				return block.offset + address - block.start;

		return -1;
	}

	private static boolean integer(TypeRef type)
	{
		return type.arrDim == 0 && (type.baseType >= StdTypes.T_BYTE && type.baseType <= StdTypes.T_LONG || type.baseType == StdTypes.T_BOOL);
	}

	public static boolean valid(Mthd method)
	{
		if (method.parSize > 64 || (method.modifier & Modifier.M_SYNC) != 0 || method.retType.baseType != StdTypes.T_VOID && !integer(method.retType))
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

	private void fixup(int address, int target, int symbol)
	{
		Fixup entry = new Fixup();
		entry.address = address - BASE;
		entry.target = target;
		entry.symbol = symbol;

		if (first == null)
			first = entry;
		else
			last.next = entry;

		last = entry;
		relocations += symbol == 0 ? 2 : 1;
	}

	public void address(int address, int target)
	{
		fixup(address, target - BASE, 0);
	}

	public void call(int address, String symbol)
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

		fixup(address, 0, MAIN + 1 + index);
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

	private void section(ByteBuffer file, String name, int type, int flags, int offset, int size, int link, int info, int align, int entry)
	{
		file.putInt(NAMES.indexOf(name)).putInt(type).putLong(flags).putLong(0).putLong(offset).putLong(size);
		file.putInt(link).putInt(info).putLong(align).putLong(entry);
	}

	private void symbol(ByteBuffer file, int name, int info, int section, int value, int size)
	{
		file.putInt(name).put((byte) info).put((byte) 0).putShort((short) section).putLong(value).putLong(size);
	}

	private void relocation(ByteBuffer file, int offset, int type, int symbol, int addend)
	{
		file.putLong(offset).putInt(type).putInt(symbol).putLong(addend);
	}

	private void pageAddress(ByteBuffer file, int offset, int symbol, int addend)
	{
		relocation(file, offset, ADR_PREL_PG_HI21, symbol, addend);
		relocation(file, offset + 4, ADD_ABS_LO12_NC, symbol, addend);
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		int split = image.codeImageOffset;
		if (compressed != null || arch == null || image.baseAddress != BASE || split <= 0 || split >= image.memBlockLen ||
				image.startCode < BASE + split || image.startCode >= BASE + image.memBlockLen)
			return false;

		appendData(image.memBlockLen);
		int[] references = arch.getImageReferenceAddresses();

		int length = NAMES.length();
		for (int i = 0; i < count; i++)
			length += symbols[i].length() + 1;

		// Keep Java methods together so direct BL displacements remain valid.
		int text = 64, entry = (image.memBlockLen - split + 15) & -16;
		int values = text + entry + 40;
		int relText = (values + dataSize + 7) & -8;
		int relData = relText + (relocations + 2) * 24;
		int table = relData + references.length * 24;
		int strings = table + (count + MAIN + 1) * 24, sections = (strings + length + 7) & -8;
		ByteBuffer file = ByteBuffer.allocate(sections + 7 * 64).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0x464C457F).putInt(0x010102);
		file.position(16);
		file.putInt(0x00B70001).putInt(1).putLong(0).putLong(0).putLong(sections).putInt(0);
		file.putInt(64).putInt(64 << 16).putInt(6 << 16 | 7);

		int start = split;
		for (Block block = blocks; block != null; block = block.next)
		{
			if (start < block.start)
			{
				file.position(text + start - split);
				file.put(image.memBlock, start, block.start - start);
			}

			file.position(values + block.offset);
			file.put(image.memBlock, block.start, block.end - block.start);
			start = block.end;
		}

		if (start < image.memBlockLen)
		{
			file.position(text + start - split);
			file.put(image.memBlock, start, image.memBlockLen - start);
		}

		// AAPCS64 main saves Java's class and instance registers and enters the kernel.
		file.position(text + entry);
		file.putInt(0xA9BF7BFD); //stp x29,x30,[sp,#-16]!
		file.putInt(0x910003FD); //mov x29,sp
		file.putInt(0xA9BF53F3); //stp x19,x20,[sp,#-16]!
		file.putInt(0x90000013); //adrp x19,startUnit
		file.putInt(0x91000273); //add x19,x19,:lo12:startUnit
		int distance = image.startCode - BASE - split - entry - 20;
		if ((distance & 3) != 0 || distance < -0x08000000 || distance >= 0x08000000)
			return false;
		file.putInt(0x94000000 | (distance >> 2 & 0x03FFFFFF));
		file.putInt(0x52800000); //mov w0,#0
		file.putInt(0xA8C153F3); //ldp x19,x20,[sp],#16
		file.putInt(0xA8C17BFD); //ldp x29,x30,[sp],#16
		file.putInt(0xD65F03C0); //ret

		file.position(relText);
		for (Fixup fix = first; fix != null; fix = fix.next)
		{
			int offset = fix.address - split;
			int target = dataOffset(fix.target);

			if (fix.symbol != 0)
				relocation(file, offset, CALL26, fix.symbol, 0);
			else if (target < 0)
				pageAddress(file, offset, TEXT, fix.target - split);
			else
				pageAddress(file, offset, DATA, target);
		}

		pageAddress(file, entry + 12, DATA, image.startUnit - BASE);

		for (int reference : references)
		{
			int offset = dataOffset(reference - BASE);
			if (offset < 0 || offset > dataSize - 8)
				return false;

			int target = (int) file.getLong(values + offset) - BASE;
			int value = dataOffset(target);
			file.putInt(values + offset, 0).putInt(values + offset + 4, 0);

			if (value < 0)
				relocation(file, offset, ABS64, TEXT, target - split);
			else
				relocation(file, offset, ABS64, DATA, value);
		}

		file.position(table + 24);
		symbol(file, 0, 3, TEXT, 0, 0);
		symbol(file, 0, 3, DATA, 0, 0);
		symbol(file, NAMES.indexOf("main"), 0x12, TEXT, entry, 40);

		int name = NAMES.length();
		for (int i = 0; i < count; i++)
		{
			symbol(file, name, 0x10, 0, 0, 0);
			name += symbols[i].length() + 1;
		}

		for (int i = 0; i < NAMES.length(); i++)
			file.put((byte) NAMES.charAt(i));

		for (int i = 0; i < count; i++)
		{
			String symbol = symbols[i];
			for (int j = 0; j < symbol.length(); j++)
				file.put((byte) symbol.charAt(j));

			file.put((byte) 0);
		}

		file.position(sections + 64);
		section(file, ".text.jaxon", 1, 6, text, values - text, 0, 0, 16, 0);
		section(file, ".data.jaxon", 1, 3, values, dataSize, 0, 0, 8, 0);
		section(file, ".rela.text.jaxon", 4, 0, relText, relData - relText, 5, TEXT, 8, 24);
		section(file, ".rela.data.jaxon", 4, 0, relData, table - relData, 5, DATA, 8, 24);
		section(file, ".symtab", 2, 0, table, strings - table, 6, MAIN, 8, 24);
		section(file, ".strtab", 3, 0, strings, length, 0, 0, 1, 0);
		data = file.array();
		return true;
	}
}

package jaxon.project;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import sjc.backend.ImageReferences;
import sjc.memory.ImageContainer;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class AndroidElf
{
	public static final int PAGE = 16384, IMAGE = PAGE * 2;
	private static final int ENTRY = 4096, DYNAMIC = PAGE + 3072;
	private static final String NAME = "libjaxon.so", CREATE = "ANativeActivity_onCreate";
	private static final String[] LIBRARIES = {"libc.so", "libandroid.so", "libdl.so", "liblog.so", "libm.so", "libz.so"};
	private static final String SECTIONS = "\0.text\0.dynstr\0.dynsym\0.hash\0.dynamic\0.shstrtab\0.got\0.rela.dyn\0.data\0.sjc\0";

	public static byte[] library(ImageContainer image, int codeOffset, ImageReferences layout) throws IOException
	{
		int code = IMAGE + codeOffset, end = IMAGE + image.memBlockLen;
		int bias = layout.getMethodExecutionBias();

		if (image.baseAddress != IMAGE || codeOffset <= 0 || code >= end || code % PAGE != 0 ||
				image.startCode < code || image.startCode >= end || image.startUnit < IMAGE || image.startUnit >= code ||
				bias <= 0 || bias % PAGE != 0)
			throw new IOException("Invalid Android ARM64 image layout");

		String[] imports = AndroidBridge.IMPORTS;
		int[] references = layout.getImageReferenceAddresses();

		int names = NAME.length() + CREATE.length() + 3;
		for (String name : imports)
			names += name.length() + 1;

		for (String name : LIBRARIES)
			names += name.length() + 1;

		int strings = (end + PAGE - 1) & -PAGE;
		int symbols = (strings + names + 7) & -8;
		int count = imports.length + 2;
		int hash = symbols + count * 24, hashSize = (count + 3) * 4;
		int rela = (hash + hashSize + 7) & -8, relaSize = (references.length + imports.length) * 24;
		int text = (rela + relaSize + PAGE - 1) & -PAGE;
		int labels = text + end - code, sections = (labels + SECTIONS.length() + 8) & -8;
		int dynamicSize = (LIBRARIES.length + 10) * 16;

		if (text > code + bias || PAGE + imports.length * 8 > DYNAMIC || DYNAMIC + dynamicSize > PAGE + 4096)
			throw new IOException("Android ARM64 image exceeds the available mapping");

		ByteBuffer out = ByteBuffer.allocate(sections + 11 * 64).order(ByteOrder.LITTLE_ENDIAN);
		out.putInt(0x464C457F).putInt(0x010102);
		out.position(16);
		out.putShort((short) 3).putShort((short) 183).putInt(1);
		out.putLong(0).putLong(64).putLong(sections);
		out.putInt(0).putShort((short) 64).putShort((short) 56).putShort((short) 6);
		out.putShort((short) 64).putShort((short) 11).putShort((short) 6);

		segment(out, 1, 5, 0, 0, PAGE, PAGE);
		segment(out, 1, 6, PAGE, PAGE, end - PAGE, PAGE);
		segment(out, 1, 4, strings, strings, text - strings, PAGE);
		segment(out, 1, 5, text, code + bias, end - code, PAGE);
		segment(out, 2, 6, DYNAMIC, DYNAMIC, dynamicSize, 8);
		segment(out, 0x6474E551, 6, 0, 0, 0, 16);

		out.position(ENTRY);
		AndroidBridge.write(out, image, bias);

		if (out.position() > PAGE)
			throw new IOException("Android NativeActivity bridge exceeds the entry page");

		int entrySize = out.position() - ENTRY;

		out.position(strings + 1);
		string(out, NAME);
		string(out, CREATE);

		for (String name : imports)
			string(out, name);

		int needed = out.position() - strings;
		for (String name : LIBRARIES)
			string(out, name);

		out.position(symbols + 24);
		out.putInt(NAME.length() + 2).putInt(0x10012).putLong(ENTRY).putLong(entrySize);

		int offset = NAME.length() + CREATE.length() + 3;
		for (String name : imports)
		{
			out.putInt(offset).putInt(0x12).putLong(0).putLong(0);
			offset += name.length() + 1;
		}

		//Only the activity entry participates in the exported symbol chain.
		out.position(hash);
		out.putInt(1).putInt(count).putInt(1);

		out.position(DYNAMIC);
		for (String name : LIBRARIES)
		{
			out.putLong(1).putLong(needed);
			needed += name.length() + 1;
		}

		out.putLong(4).putLong(hash);
		out.putLong(5).putLong(strings);
		out.putLong(6).putLong(symbols);
		out.putLong(7).putLong(rela);
		out.putLong(8).putLong(relaSize);
		out.putLong(9).putLong(24);
		out.putLong(10).putLong(names);
		out.putLong(11).putLong(24);
		out.putLong(14).putLong(1);
		out.putLong(0).putLong(0);

		//Method objects live in the writable mapping. Only instructions execute at the bias.
		out.position(IMAGE);
		out.put(image.memBlock, 0, codeOffset);

		out.position(text);
		out.put(image.memBlock, codeOffset, end - code);

		int[] words = layout.getMethodDataAddresses();
		for (int where : words)
		{
			if ((where & 7) != 0 || where < code || where > end - 8)
				throw new IOException("Invalid Android method data at " + where);

			out.position(where);
			out.put(image.memBlock, where - IMAGE, 8);
		}

		out.position(rela);
		int word = 0;
		for (int where : references)
		{
			if ((where & 7) != 0 || where < IMAGE || where > end - 8)
				throw new IOException("Invalid Android relocation at " + where);

			if (where >= code)
			{
				while (word < words.length && words[word] < where)
					word++;

				if (word == words.length || words[word] != where)
					throw new IOException("Android relocation inside instructions at " + where);
			}

			int pointer = (int) out.getLong(where);
			if (pointer < IMAGE || pointer >= end)
				throw new IOException("Android relocation outside image at " + where);
			out.putLong(where).putLong(1027).putLong(pointer); //R_AARCH64_RELATIVE
		}

		for (int i = 0; i < imports.length; i++)
			out.putLong(PAGE + i * 8).putInt(1025).putInt(i + 2).putLong(0); //R_AARCH64_GLOB_DAT

		out.position(labels);
		string(out, SECTIONS);

		out.position(sections + 64);
		section(out, ".text", 1, 6, ENTRY, ENTRY, entrySize, 0, 0, 16, 0);
		section(out, ".dynstr", 3, 2, strings, strings, names, 0, 0, 1, 0);
		section(out, ".dynsym", 11, 2, symbols, symbols, count * 24, 2, 1, 8, 24);
		section(out, ".hash", 5, 2, hash, hash, hashSize, 3, 0, 4, 4);
		section(out, ".dynamic", 6, 3, DYNAMIC, DYNAMIC, dynamicSize, 2, 0, 8, 16);
		section(out, ".shstrtab", 3, 0, labels, 0, SECTIONS.length() + 1, 0, 0, 1, 0);
		section(out, ".got", 1, 3, PAGE, PAGE, imports.length * 8, 0, 0, 8, 8);
		section(out, ".rela.dyn", 4, 2, rela, rela, relaSize, 3, 0, 8, 24);
		section(out, ".data", 1, 3, IMAGE, IMAGE, image.memBlockLen, 0, 0, 8, 0);
		section(out, ".sjc", 1, 6, text, code + bias, end - code, 0, 0, 8, 0);

		return out.array();
	}

	private static void string(ByteBuffer out, String name)
	{
		for (int i = 0; i < name.length(); i++)
			out.put((byte) name.charAt(i));

		out.put((byte) 0);
	}

	private static void segment(ByteBuffer out, int type, int flags, int offset, int address, int size, int align)
	{
		out.putInt(type).putInt(flags).putLong(offset).putLong(address).putLong(address);
		out.putLong(size).putLong(size).putLong(align);
	}

	private static void section(ByteBuffer out, String name, int type, int flags, int offset, int address,
			int size, int link, int info, int align, int entry)
	{
		out.putInt(SECTIONS.indexOf(name)).putInt(type).putLong(flags).putLong(address);
		out.putLong(offset).putLong(size).putInt(link).putInt(info).putLong(align).putLong(entry);
	}
}

/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.output;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class ELFLibrary extends SharedLibrary
{
	private static final int TEXT = 4096;
	private static final String SECTIONS = "\0.text\0.dynstr\0.dynsym\0.hash\0.dynamic\0.shstrtab\0";

	@Override
	protected byte[] encode(ByteBuffer code)
	{
		int word = amd64 ? 8 : 4, symbol = amd64 ? 24 : 16;
		int names = name.length() + 2;
		for (Method export = exports; export != null; export = export.nextExport)
			names += export.method.name.length() + 1;

		int strings = TEXT + code.position();
		int symbols = (strings + names + 7) & -8;
		int hash = symbols + (count + 1) * symbol;
		int dynamic = (hash + (count + 4) * 4 + 4095) & -4096;
		int labels = dynamic + 14 * word;
		int sections = (labels + SECTIONS.length() + 8) & -8;
		int sectionSize = amd64 ? 64 : 40;
		ByteBuffer file = ByteBuffer.allocate(sections + 7 * sectionSize).order(ByteOrder.LITTLE_ENDIAN);

		int header = amd64 ? 64 : 52;
		file.putInt(0x464C457F).put((byte) (amd64 ? 2 : 1)).put((byte) 1).put((byte) 1);
		file.position(16);
		file.putShort((short) 3).putShort((short) (amd64 ? 62 : 3)).putInt(1);
		value(file, 0);
		value(file, header);
		value(file, sections);
		file.putInt(0).putShort((short) header).putShort((short) (amd64 ? 56 : 32)).putShort((short) 4);
		file.putShort((short) sectionSize).putShort((short) 7).putShort((short) 6);

		segment(file, 1, 5, 0, dynamic, 4096);
		segment(file, 1, 6, dynamic, labels - dynamic, 4096);
		segment(file, 2, 6, dynamic, labels - dynamic, word);
		segment(file, 0x6474E551, 6, 0, 0, 16); //non-executable GNU stack

		file.position(TEXT);
		file.put(code.array(), 0, code.position());
		file.position(strings + 1);
		string(file, name);

		// One SysV hash bucket chains all symbols after the reserved null entry.
		file.position(hash);
		file.putInt(1).putInt(count + 1).putInt(1).putInt(0);

		int index = 1, offset = name.length() + 2;
		for (Method export = exports; export != null; export = export.nextExport)
		{
			file.position(strings + offset);
			string(file, export.method.name);
			file.position(symbols + index * symbol);
			file.putInt(offset);

			if (amd64)
				function(file);

			value(file, TEXT + export.entry);
			value(file, export.length);

			if (!amd64)
				function(file);

			file.putInt(hash + (index + 3) * 4, index == count ? 0 : index + 1);
			offset += export.method.name.length() + 1;
			index++;
		}

		file.position(dynamic);
		tag(file, 4, hash);
		tag(file, 5, strings);
		tag(file, 6, symbols);
		tag(file, 10, names);
		tag(file, 11, symbol);
		tag(file, 14, 1);
		tag(file, 0, 0);

		file.position(labels);
		string(file, SECTIONS);
		file.position(sections + sectionSize);
		section(file, ".text", 1, 6, TEXT, code.position(), 0, 0, 16, 0);
		section(file, ".dynstr", 3, 2, strings, names, 0, 0, 1, 0);
		section(file, ".dynsym", 11, 2, symbols, hash - symbols, 2, 1, word, symbol);
		section(file, ".hash", 5, 2, hash, (count + 4) * 4, 3, 0, 4, 4);
		section(file, ".dynamic", 6, 3, dynamic, labels - dynamic, 2, 0, word, 2 * word);
		section(file, ".shstrtab", 3, 0, labels, SECTIONS.length(), 0, 0, 1, 0);
		return file.array();
	}

	private void function(ByteBuffer file)
	{
		file.put((byte) 0x12).put((byte) 0).putShort((short) 1);
	}

	private void value(ByteBuffer file, int value)
	{
		if (amd64)
			file.putLong(value);
		else
			file.putInt(value);
	}

	private void tag(ByteBuffer file, int type, int data)
	{
		value(file, type);
		value(file, data);
	}

	private void segment(ByteBuffer file, int type, int flags, int offset, int size, int align)
	{
		file.putInt(type);

		if (amd64)
			file.putInt(flags);

		value(file, offset);
		value(file, offset);
		value(file, offset);
		value(file, size);
		value(file, size);

		if (!amd64)
			file.putInt(flags);

		value(file, align);
	}

	private void section(ByteBuffer file, String label, int type, int flags, int offset, int size, int link, int info, int align, int entry)
	{
		file.putInt(SECTIONS.indexOf(label)).putInt(type);
		value(file, flags);
		value(file, flags == 0 ? 0 : offset);
		value(file, offset);
		value(file, size);
		file.putInt(link).putInt(info);
		value(file, align);
		value(file, entry);
	}
}

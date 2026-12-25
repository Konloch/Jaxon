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
import java.util.ArrayList;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class ELFLibrary extends SharedLibrary
{
	private static final int TEXT = 4096;
	private static final String SECTIONS = "\0.text\0.dynstr\0.dynsym\0.hash\0.dynamic\0.shstrtab\0";
	private static final String DATA_SECTIONS = SECTIONS + ".data\0";
	private static final String IMPORT_SECTIONS = DATA_SECTIONS + ".got\0.rela.dyn\0.rel.dyn\0";
	private static final String BSS_SECTIONS = IMPORT_SECTIONS + ".bss\0";
	private boolean elf64;

	@Override
	protected byte[] encode(ByteBuffer code)
	{
		elf64 = amd64 || arm64;
		int page = arm64 ? 65536 : 4096;
		int word = elf64 ? 8 : 4, symbol = elf64 ? 24 : 16;
		int names = name.length() + 2;
		for (Method export = exports; export != null; export = export.nextExport)
			names += export.method.name.length() + 1;

		ArrayList<String> libraries = new ArrayList<>();
		int imported = 0;
		for (Import entry = imports; entry != null; entry = entry.next)
		{
			imported++;
			names += entry.symbol.length() + 1;

			if (!libraries.contains(entry.library))
			{
				libraries.add(entry.library);
				names += entry.library.length() + 1;
			}
		}

		int strings = TEXT + code.position();
		int symbols = (strings + names + 7) & -8;
		int hash = symbols + (count + imported + 1) * symbol;
		int hashSize = (count + imported + 4) * 4;
		int relocation = elf64 ? 24 : 8;
		int relocations = (hash + hashSize + word - 1) & -word;
		int dynamic = (relocations + imported * relocation + page - 1) & -page;
		int tags = (imports == null ? 7 : 10 + libraries.size()) + (dispose >= 0 ? 1 : 0);
		int got = dynamic + tags * 2 * word;
		int data = (got + imported * word + 7) & -8;
		int labels = data + state.length;
		String table = zeroBytes > 0 ? BSS_SECTIONS : imports != null ? IMPORT_SECTIONS : state.length == 0 ? SECTIONS : DATA_SECTIONS;
		int sections = (labels + table.length() + 8) & -8;
		int sectionSize = elf64 ? 64 : 40;
		int sectionCount = (state.length == 0 ? 7 : 8) + (imports == null ? 0 : 2) + (zeroBytes > 0 ? 1 : 0);
		ByteBuffer file = ByteBuffer.allocate(sections + sectionCount * sectionSize).order(ByteOrder.LITTLE_ENDIAN);

		int header = elf64 ? 64 : 52;
		file.putInt(0x464C457F).put((byte) (elf64 ? 2 : 1)).put((byte) 1).put((byte) 1);
		file.position(16);
		file.putShort((short) 3).putShort((short) (arm64 ? 183 : amd64 ? 62 : 3)).putInt(1);
		value(file, 0);
		value(file, header);
		value(file, sections);
		file.putInt(0).putShort((short) header).putShort((short) (elf64 ? 56 : 32)).putShort((short) 4);
		file.putShort((short) sectionSize).putShort((short) sectionCount).putShort((short) 6);

		segment(file, 1, 5, 0, dynamic, 0, page);
		segment(file, 1, 6, dynamic, labels - dynamic, zeroBytes, page);
		segment(file, 2, 6, dynamic, got - dynamic, 0, word);
		segment(file, 0x6474E551, 6, 0, 0, 0, 16); //non-executable GNU stack

		if (state.length > 0 || zeroBytes > 0)
			patchState(code, data - TEXT);

		file.position(TEXT);
		file.put(code.array(), 0, code.position());
		file.position(strings + 1);
		string(file, name);

		// Only defined symbols participate in the export lookup chain.
		file.position(hash);
		file.putInt(1).putInt(count + imported + 1).putInt(1).putInt(0);

		int index = 1, offset = name.length() + 2;
		for (Method export = exports; export != null; export = export.nextExport)
		{
			file.position(strings + offset);
			string(file, export.method.name);
			file.position(symbols + index * symbol);
			file.putInt(offset);

			if (elf64)
				function(file, 1);

			value(file, TEXT + export.entry);
			value(file, export.length);

			if (!elf64)
				function(file, 1);

			file.putInt(hash + (index + 3) * 4, index == count ? 0 : index + 1);
			offset += export.method.name.length() + 1;
			index++;
		}

		// The loader fills one GOT slot per imported function using GLOB_DAT.
		int slot = got, address = relocations;
		for (Import entry = imports; entry != null; entry = entry.next)
		{
			file.position(strings + offset);
			string(file, entry.symbol);
			file.position(symbols + index * symbol);
			file.putInt(offset);

			if (!elf64)
				file.position(file.position() + 8);

			function(file, 0);
			file.position(address);
			value(file, slot);

			if (elf64)
				file.putInt(arm64 ? 1025 : 6).putInt(index).putLong(0);
			else
				file.putInt(index << 8 | 6);

			thunk(file, TEXT + entry.offset, slot);
			offset += entry.symbol.length() + 1;
			index++;
			address += relocation;
			slot += word;
		}

		file.position(dynamic);
		for (int i = 0; i < libraries.size(); i++)
		{
			String library = libraries.get(i);
			tag(file, 1, offset);
			int next = file.position();
			file.position(strings + offset);
			string(file, library);
			file.position(next);
			offset += library.length() + 1;
		}

		tag(file, 4, hash);
		tag(file, 5, strings);
		tag(file, 6, symbols);
		tag(file, 10, names);
		tag(file, 11, symbol);
		tag(file, 14, 1);

		if (dispose >= 0)
			tag(file, 13, TEXT + dispose); //DT_FINI

		if (imports != null)
		{
			tag(file, elf64 ? 7 : 17, relocations);
			tag(file, elf64 ? 8 : 18, imported * relocation);
			tag(file, elf64 ? 9 : 19, relocation);
		}

		tag(file, 0, 0);

		file.position(data);
		file.put(state);

		file.position(labels);
		string(file, table);
		file.position(sections + sectionSize);
		section(file, ".text", 1, 6, TEXT, code.position(), 0, 0, 16, 0);
		section(file, ".dynstr", 3, 2, strings, names, 0, 0, 1, 0);
		section(file, ".dynsym", 11, 2, symbols, hash - symbols, 2, 1, word, symbol);
		section(file, ".hash", 5, 2, hash, hashSize, 3, 0, 4, 4);
		section(file, ".dynamic", 6, 3, dynamic, got - dynamic, 2, 0, word, 2 * word);
		section(file, ".shstrtab", 3, 0, labels, table.length(), 0, 0, 1, 0);

		if (state.length > 0)
			section(file, ".data", 1, 3, data, state.length, 0, 0, 8, 0);

		if (zeroBytes > 0)
			section(file, ".bss", 8, 3, labels, zeroBytes, 0, 0, (labels & 7) == 0 ? 8 : 1, 0);

		if (imports != null)
		{
			section(file, ".got", 1, 3, got, imported * word, 0, 0, word, word);
			section(file, elf64 ? ".rela.dyn" : ".rel.dyn", elf64 ? 4 : 9, 2, relocations, imported * relocation, 3, 0, word, relocation);
		}

		return file.array();
	}

	private void thunk(ByteBuffer file, int address, int slot)
	{
		file.position(address);

		if (arm64)
		{
			int pages = (slot >> 12) - (address >> 12);
			file.putInt(0x90000010 | (pages & 3) << 29 | (pages >> 2 & 0x7FFFF) << 5); //adrp x16,got
			file.putInt(0xF9400210 | (slot & 4095) >> 3 << 10); //ldr x16,[x16,#offset]
			file.putInt(0xD61F0200); //br x16
		}
		else if (amd64)
			file.putShort((short) 0x25FF).putInt(slot - address - 6); //jmp [rip+disp32]
		else
		{
			file.put((byte) 0xE8).putInt(0).put((byte) 0x58); //call next; pop eax
			file.putShort((short) 0xA0FF).putInt(slot - address - 5); //jmp [eax+disp32]
		}
	}

	private void function(ByteBuffer file, int section)
	{
		file.put((byte) 0x12).put((byte) 0).putShort((short) section);
	}

	private void value(ByteBuffer file, int value)
	{
		if (elf64)
			file.putLong(value);
		else
			file.putInt(value);
	}

	private void tag(ByteBuffer file, int type, int data)
	{
		value(file, type);
		value(file, data);
	}

	private void segment(ByteBuffer file, int type, int flags, int offset, int size, int zero, int align)
	{
		file.putInt(type);

		if (elf64)
			file.putInt(flags);

		value(file, offset);
		value(file, offset);
		value(file, offset);
		value(file, size);
		value(file, size + zero);

		if (!elf64)
			file.putInt(flags);

		value(file, align);
	}

	private void section(ByteBuffer file, String label, int type, int flags, int offset, int size, int link, int info, int align, int entry)
	{
		file.putInt(BSS_SECTIONS.indexOf(label)).putInt(type);
		value(file, flags);
		value(file, flags == 0 ? 0 : offset);
		value(file, offset);
		value(file, size);
		file.putInt(link).putInt(info);
		value(file, align);
		value(file, entry);
	}
}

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
public class WinDLL extends SharedLibrary
{
	private static final int HEADER = 512, TEXT = 4096;

	private static class ImportDirectory
	{
		final ArrayList<String> libraries = new ArrayList<>();
		int start, descriptors, lookup, table, size, end;
	}

	@Override
	protected byte[] encode(ByteBuffer code)
	{
		int names = 40 + count * 10 + name.length() + 1;
		for (Method export = exports; export != null; export = export.nextExport)
			names += export.method.name.length() + 1;

		int entry = dispose < 0 ? 0 : TEXT + code.position();
		int raw = (code.position() + (entry == 0 ? 0 : 24) + 511) & -512;
		int data = (TEXT + raw + 4095) & -4096;
		int reloc = (names + 3) & -4;
		ImportDirectory directory = layout(reloc + 12);
		int readOnly = (directory.end + 511) & -512;
		int writable = (state.length + 511) & -512;
		int address = (data + readOnly + 4095) & -4096;
		ByteBuffer file = ByteBuffer.allocate(HEADER + raw + readOnly + writable).order(ByteOrder.LITTLE_ENDIAN);
		header(file, raw, data, readOnly, names, reloc, address, writable, directory, entry);

		if (writable != 0 || zeroBytes != 0)
			patchState(code, address - TEXT);

		if (writable != 0)
		{
			file.position(HEADER + raw + readOnly);
			file.put(state);
		}

		file.position(HEADER);
		file.put(code.array(), 0, code.position());

		if (entry != 0)
			dllMain(file);

		directory(file, HEADER + raw, data, reloc);

		if (imports != null)
			writeImports(file, HEADER + raw, data, directory);

		return file.array();
	}

	private void dllMain(ByteBuffer file)
	{
		// Only DLL_PROCESS_DETACH (reason zero) releases the mappings owned by this image.
		if (arm64)
		{
			file.putInt(0x35000081); //cbnz w1, success
			file.putInt(0xA9BF7BFD); //stp x29, x30, [sp, #-16]!
			file.putInt(0x94000000 | ((HEADER + dispose - file.position()) >> 2 & 0x03FFFFFF));
			file.putInt(0xA8C17BFD); //ldp x29, x30, [sp], #16
			file.putInt(0x52800020).putInt(0xD65F03C0); //mov w0, #1; ret
		}
		else if (amd64)
		{
			file.putInt(0x0D75D285); //test edx, edx; jne success
			file.putInt(0x28EC8348); //sub rsp, 40
			file.put((byte) 0xE8).putInt(HEADER + dispose - file.position() - 4);
			file.putInt(0x28C48348); //add rsp, 40
			file.put((byte) 0xB8).putInt(1).put((byte) 0xC3); //mov eax, 1; ret
		}
		else
		{
			file.putInt(0x08247C83).put((byte) 0); //cmp dword [esp + 8], 0
			file.putShort((short) 0x0575); //jne success
			file.put((byte) 0xE8).putInt(HEADER + dispose - file.position() - 4);
			file.put((byte) 0xB8).putInt(1).put((byte) 0xC2).putShort((short) 12); //mov eax, 1; ret 12
		}
	}

	private ImportDirectory layout(int start)
	{
		ImportDirectory directory = new ImportDirectory();
		directory.end = start;

		if (imports == null)
			return directory;

		int width = amd64 || arm64 ? 8 : 4;
		int names = 0;
		for (Import item = imports; item != null; item = item.next)
		{
			if (!directory.libraries.contains(item.library))
			{
				directory.libraries.add(item.library);
				directory.size += width;
				names += (item.library.length() + 2) & -2;
			}

			directory.size += width;
			names += (item.symbol.length() + 4) & -2;
		}

		directory.start = start;
		directory.descriptors = (directory.libraries.size() + 1) * 20;
		directory.lookup = (start + directory.descriptors + width - 1) & -width;
		directory.table = directory.lookup + directory.size;
		directory.end = directory.table + directory.size + names;
		return directory;
	}

	private void writeImports(ByteBuffer file, int start, int data, ImportDirectory directory)
	{
		int width = amd64 || arm64 ? 8 : 4;
		int descriptor = start + directory.start, offset = 0;
		file.position(start + directory.table + directory.size);
		for (int i = 0; i < directory.libraries.size(); i++)
		{
			String library = directory.libraries.get(i);
			file.putInt(descriptor, data + directory.lookup + offset);
			file.putInt(descriptor + 12, data + file.position() - start);
			file.putInt(descriptor + 16, data + directory.table + offset);
			descriptor += 20;
			string(file, library);
			file.position((file.position() + 1) & -2);

			for (Import item = imports; item != null; item = item.next)
			{
				if (!item.library.equals(library))
					continue;

				int hint = data + file.position() - start;
				file.putInt(start + directory.lookup + offset, hint);
				file.putInt(start + directory.table + offset, hint);
				file.putShort((short) 0);
				string(file, item.symbol);
				file.position((file.position() + 1) & -2);
				thunk(file, item.offset, data + directory.table + offset);
				offset += width;
			}

			offset += width;
		}
	}

	private void thunk(ByteBuffer file, int offset, int address)
	{
		int position = file.position(), pc = TEXT + offset;
		file.position(HEADER + offset);

		if (arm64)
		{
			int pages = (address >> 12) - (pc >> 12);
			file.putInt(0x90000010 | (pages & 3) << 29 | (pages >> 2 & 0x7FFFF) << 5); //adrp x16, page
			file.putInt(0xF9400210 | (address & 4095) >> 3 << 10); //ldr x16, [x16, offset]
			file.putInt(0xD61F0200); //br x16
		}
		else if (amd64)
		{
			file.putShort((short) 0x25FF).putInt(address - pc - 6); //jmp [rip + offset]
		}
		else
		{
			file.put((byte) 0xE8).putInt(0); //call next
			file.put((byte) 0x58); //pop eax
			file.putShort((short) 0xA0FF).putInt(address - pc - 5); //jmp [eax + offset]
		}

		file.position(position);
	}

	private void header(ByteBuffer file, int raw, int data, int readOnly, int names, int reloc, int address, int writable, ImportDirectory entries, int entry)
	{
		boolean wide = amd64 || arm64;
		int machine = arm64 ? 0xAA64 : amd64 ? 0x8664 : 0x14C;
		int memory = zeroBytes == 0 ? writable : state.length + zeroBytes;

		file.putShort((short) 0x5A4D);
		file.putInt(0x3C, 0x40);
		file.position(0x40);
		file.putInt(0x4550).putShort((short) machine).putShort((short) (memory == 0 ? 2 : 3));
		file.position(0x54);
		file.putShort((short) (wide ? 240 : 224)).putShort((short) (wide ? 0x2022 : 0x2102));

		int opt = 0x58;
		file.putShort((short) (wide ? 0x20B : 0x10B));
		file.putInt(opt + 4, raw);
		file.putInt(opt + 8, readOnly + writable);
		file.putInt(opt + 12, zeroBytes);
		file.putInt(opt + 16, entry);
		file.putInt(opt + 20, TEXT);

		if (wide)
			file.position(opt + 24).putLong(0x180000000L);
		else
			file.position(opt + 24).putInt(data).putInt(0x10000000);

		file.putInt(4096).putInt(HEADER).putInt(6).putInt(0).putInt(6);
		file.putInt(opt + 56, (address + memory + 4095) & -4096);
		file.putInt(opt + 60, HEADER);
		file.putInt(opt + 68, 0x01400003); //NX, dynamic base, console subsystem
		file.position(opt + 72);

		if (wide)
			file.putLong(0x100000).putLong(4096).putLong(0x100000).putLong(4096);
		else
			file.putInt(0x100000).putInt(4096).putInt(0x100000).putInt(4096);

		file.putInt(0).putInt(16);
		int directory = file.position();
		file.putInt(data).putInt(names);
		file.putInt(directory + 40, data + reloc);
		file.putInt(directory + 44, 12);

		if (imports != null)
		{
			file.putInt(directory + 8, data + entries.start);
			file.putInt(directory + 12, entries.descriptors);
			file.putInt(directory + 96, data + entries.table);
			file.putInt(directory + 100, entries.size);
		}

		file.position(directory + 128);
		section(file, ".text", TEXT, raw, raw, HEADER, 0x60000020);
		section(file, ".rdata", data, readOnly, readOnly, HEADER + raw, 0x40000040);

		if (memory != 0)
			section(file, ".data", address, memory, writable, writable == 0 ? 0 : HEADER + raw + readOnly, writable == 0 ? 0xC0000080 : 0xC0000040);
	}

	private void section(ByteBuffer file, String name, int address, int memory, int size, int offset, int flags)
	{
		int start = file.position();
		string(file, name);
		file.position(start + 8);
		file.putInt(memory).putInt(address).putInt(size).putInt(offset);
		file.position(start + 36);
		file.putInt(flags);
	}

	private void directory(ByteBuffer file, int start, int data, int reloc)
	{
		int functions = 40, pointers = functions + count * 4, ordinals = pointers + count * 4;
		file.position(start + 12);
		file.putInt(data + ordinals + count * 2).putInt(1).putInt(count).putInt(count);
		file.putInt(data + functions).putInt(data + pointers).putInt(data + ordinals);
		file.position(start + ordinals + count * 2);
		string(file, name);

		int index = 0;
		for (Method export = exports; export != null; export = export.nextExport)
		{
			file.putInt(start + functions + index * 4, TEXT + export.entry);
			file.putInt(start + pointers + index * 4, data + file.position() - start);
			int position = file.position();
			file.position(start + ordinals + index * 2);
			file.putShort((short) index++);
			file.position(position);
			string(file, export.method.name);
		}

		// All calls are relative. An empty relocation block allows rebasing.
		file.position(start + reloc);
		file.putInt(TEXT).putInt(12).putInt(0);
	}
}

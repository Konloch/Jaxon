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
public class WinDLL extends SharedLibrary
{
	private static final int HEADER = 512, TEXT = 4096;

	@Override
	protected byte[] encode(ByteBuffer code)
	{
		int names = 40 + count * 10 + name.length() + 1;
		for (Method export = exports; export != null; export = export.nextExport)
			names += export.method.name.length() + 1;

		int raw = (code.position() + 511) & -512;
		int data = (TEXT + raw + 4095) & -4096;
		int reloc = (names + 3) & -4;
		int readOnly = (reloc + 12 + 511) & -512;
		ByteBuffer file = ByteBuffer.allocate(HEADER + raw + readOnly).order(ByteOrder.LITTLE_ENDIAN);
		header(file, raw, data, readOnly, names, reloc);

		file.position(HEADER);
		file.put(code.array(), 0, code.position());
		directory(file, HEADER + raw, data, reloc);
		return file.array();
	}

	private void header(ByteBuffer file, int raw, int data, int readOnly, int names, int reloc)
	{
		file.putShort((short) 0x5A4D);
		file.putInt(0x3C, 0x40);
		file.position(0x40);
		file.putInt(0x4550).putShort((short) (amd64 ? 0x8664 : 0x14C)).putShort((short) 2);
		file.position(0x54);
		file.putShort((short) (amd64 ? 240 : 224)).putShort((short) (amd64 ? 0x2022 : 0x2102));

		int opt = 0x58;
		file.putShort((short) (amd64 ? 0x20B : 0x10B));
		file.putInt(opt + 4, raw);
		file.putInt(opt + 8, readOnly);
		file.putInt(opt + 20, TEXT);

		if (amd64)
			file.position(opt + 24).putLong(0x180000000L);
		else
			file.position(opt + 24).putInt(data).putInt(0x10000000);

		file.putInt(4096).putInt(HEADER).putInt(6).putInt(0).putInt(6);
		file.putInt(opt + 56, (data + readOnly + 4095) & -4096);
		file.putInt(opt + 60, HEADER);
		file.putInt(opt + 68, 0x01400003); //NX, dynamic base, console subsystem
		file.position(opt + 72);

		if (amd64)
			file.putLong(0x100000).putLong(4096).putLong(0x100000).putLong(4096);
		else
			file.putInt(0x100000).putInt(4096).putInt(0x100000).putInt(4096);

		file.putInt(0).putInt(16);
		int directory = file.position();
		file.putInt(data).putInt(names);
		file.putInt(directory + 40, data + reloc);
		file.putInt(directory + 44, 12);
		file.position(directory + 128);
		section(file, ".text", TEXT, raw, HEADER, 0x60000020);
		section(file, ".rdata", data, readOnly, HEADER + raw, 0x40000040);
	}

	private void section(ByteBuffer file, String name, int address, int size, int offset, int flags)
	{
		int start = file.position();
		string(file, name);
		file.position(start + 8);
		file.putInt(size).putInt(address).putInt(size).putInt(offset);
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

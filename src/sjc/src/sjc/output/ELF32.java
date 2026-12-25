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
import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @date 12/22/2026
 */
public class ELF32 extends OutputFormat
{
	private static final int PAGE = 4096, IMAGE = 2 * PAGE, ENTRY = 0x140;
	private static final int LOAD = 1, DYNAMIC = 2, INTERP = 3, PHDR = 6, GNU_STACK = 0x6474E551;
	private static final int READ = 4, WRITE = 2, EXECUTE = 1;
	private BinWriter writer;
	private TextPrinter out;
	private boolean freebsd;

	@Override
	public boolean setParameter(String parm, TextPrinter v)
	{
		freebsd = parm.equals("freebsd");
		return freebsd;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter v)
	{
		if (!freebsd)
		{
			v.println("elf32 requires freebsd");
			return false;
		}

		writer = io.getNewBinWriter();
		out = v;
		return true;
	}

	@Override
	public boolean writeOutput(ImageContainer img, ImageContainer compressed, int originalLength)
	{
		int base = img.baseAddress - IMAGE, code = img.codeImageOffset;

		if (compressed != null || base < 0x10000 || (base & (PAGE - 1)) != 0 || img.memBlockLen < 32 || img.memBlock[29] != 4 ||
				code <= 0 || code >= img.memBlockLen || (code & (PAGE - 1)) != 0 ||
				img.startUnit < img.baseAddress || img.startUnit - img.baseAddress >= code ||
				img.startCode - img.baseAddress < code || img.startCode - img.baseAddress >= img.memBlockLen)
		{
			out.println("elf32 requires an uncompressed, page-aligned 32-bit image");
			return false;
		}

		int count = 7, path = 52 + count * 32;
		String loader = "/libexec/ld-elf.so.1";
		ByteBuffer header = ByteBuffer.allocate(IMAGE).order(ByteOrder.LITTLE_ENDIAN);
		header.putInt(0x464C457F).putInt(0x09010101); //ELF32, little endian, FreeBSD
		header.position(16);
		header.putInt(0x00030002).putInt(1).putInt(base + ENTRY).putInt(52);
		header.position(40);
		header.putShort((short) 52).putShort((short) 32).putShort((short) count);

		int size = imports(header, base);
		header.position(52);
		segment(header, PHDR, READ, 52, base + 52, count * 32);
		segment(header, INTERP, READ, path, base + path, loader.length() + 1);
		segment(header, LOAD, READ | EXECUTE, 0, base, PAGE);
		segment(header, LOAD, READ | WRITE, PAGE, base + PAGE, PAGE + code);
		segment(header, LOAD, READ | EXECUTE, IMAGE + code, img.baseAddress + code, img.memBlockLen - code);
		segment(header, DYNAMIC, READ | WRITE, PAGE, base + PAGE, size);
		segment(header, GNU_STACK, READ | WRITE, 0, 0, 0);
		string(header, loader);

		//The i386 loader leaves argc, argv and the environment on the initial stack.
		header.position(ENTRY);
		header.put((byte) 0x89).put((byte) 0x25).putInt(img.baseAddress - 4); //mov [slot],esp
		header.put((byte) 0xBF).putInt(img.startUnit); //mov edi, SJC class descriptor
		header.put((byte) 0xE8).putInt(img.startCode - (base + ENTRY + 16));

		header.put((byte) 0x6A).put((byte) 0); //exit status
		header.put((byte) 0x50); //dummy return address
		header.put((byte) 0xB8).putInt(1);
		header.put((byte) 0xCD).put((byte) 0x80);

		if (!writer.open("OUT_LIN.O"))
			return false;

		boolean written = writer.write(header.array(), 0, IMAGE) && img.appendImage(writer);
		writer.close();
		return written;
	}

	private static void segment(ByteBuffer header, int type, int flags, int offset, int address, int size)
	{
		header.putInt(type).putInt(offset).putInt(address).putInt(address);
		header.putInt(size).putInt(size).putInt(flags);
		header.putInt(type == INTERP ? 1 : type == PHDR || type == DYNAMIC ? 4 : PAGE);
	}

	private static int imports(ByteBuffer header, int base)
	{
		int strings = PAGE + 0x100, symbols = PAGE + 0x140, hash = PAGE + 0x190, rel = PAGE + 0x1B0;
		header.position(strings + 1);
		int libc = string(header, "libc.so.7") - strings;
		int open = string(header, "dlopen") - strings;
		int lookup = string(header, "dlsym") - strings;
		int environment = string(header, "environ") - strings;
		int program = string(header, "__progname") - strings;
		int length = header.position() - strings;

		//FreeBSD libc expects the executable to define environ and __progname.
		int image = base + IMAGE;
		header.position(symbols + 16);
		header.putInt(open).putInt(0).putInt(0).putInt(0x12);
		header.putInt(lookup).putInt(0).putInt(0).putInt(0x12);
		header.putInt(environment).putInt(image - 16).putInt(4).putInt(0x10011);
		header.putInt(program).putInt(image - 20).putInt(4).putInt(0x10011);
		header.putInt(IMAGE - 20, base + strings);

		//One SysV hash bucket links all four symbols.
		header.position(hash);
		header.putInt(1).putInt(5).putInt(1);
		header.putInt(0).putInt(2).putInt(3).putInt(4).putInt(0);

		header.position(rel);
		header.putInt(image - 12).putInt(1 << 8 | 6); //R_386_GLOB_DAT
		header.putInt(image - 8).putInt(2 << 8 | 6);

		header.position(PAGE);
		header.putInt(1).putInt(libc); //DT_NEEDED
		header.putInt(4).putInt(base + hash); //DT_HASH
		header.putInt(5).putInt(base + strings); //DT_STRTAB
		header.putInt(6).putInt(base + symbols); //DT_SYMTAB
		header.putInt(17).putInt(base + rel); //DT_REL
		header.putInt(18).putInt(16); //DT_RELSZ
		header.putInt(19).putInt(8); //DT_RELENT
		header.putInt(10).putInt(length); //DT_STRSZ
		header.putInt(11).putInt(16); //DT_SYMENT
		header.putInt(0).putInt(0);
		return header.position() - PAGE;
	}

	private static int string(ByteBuffer header, String value)
	{
		int offset = header.position();
		for (int i = 0; i < value.length(); i++)
			header.put((byte) value.charAt(i));

		header.put((byte) 0);
		return offset;
	}
}

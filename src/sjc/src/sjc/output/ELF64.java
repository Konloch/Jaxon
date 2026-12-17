/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.output;

import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * @author Konloch
 * @since 12/11/2026
 */
public class ELF64 extends OutputFormat
{
	public boolean arm64;
	private int page, image;
	private static final int LOAD = 1, DYNAMIC = 2, INTERP = 3, PHDR = 6, GNU_STACK = 0x6474E551;
	private static final int READ = 4, WRITE = 2, EXECUTE = 1;
	private BinWriter bin;
	private TextPrinter out;
	private boolean dynamic;

	@Override
	public boolean setParameter(String parm, TextPrinter v)
	{
		if (!parm.equals("dynamic"))
		{
			v.println("elf64 accepts dynamic for shared library support");
			return false;
		}

		dynamic = true;
		return true;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter v)
	{
		bin = io.getNewBinWriter();
		out = v;
		return true;
	}

	@Override
	public boolean writeOutput(ImageContainer img, ImageContainer compressed, int originalLength)
	{
		page = arm64 ? 65536 : 4096;
		image = 2 * page;
		int base = img.baseAddress - image, code = img.codeImageOffset;

		if (compressed != null || base < 0x10000 || (base & (page - 1)) != 0 || img.memBlockLen < 32 || img.memBlock[29] != 8 ||
				code <= 0 || code >= img.memBlockLen || (code & (page - 1)) != 0 ||
				img.startUnit < img.baseAddress || img.startUnit - img.baseAddress >= code ||
				img.startCode - img.baseAddress < code || img.startCode - img.baseAddress >= img.memBlockLen)
		{
			out.println("elf64 requires an uncompressed, page-aligned 64-bit image");
			return false;
		}

		int entry = dynamic ? 0x200 : 0x140, count = dynamic ? 7 : 4;
		byte[] header = new byte[image];
		put(header, 0, 0x464C457F);
		put(header, 4, 0x010102); //64 bit, little endian, version 1
		put(header, 16, arm64 ? 0x00B70002 : 0x003E0002); //ET_EXEC
		put(header, 20, 1);
		put(header, 24, base + entry);
		put(header, 32, 64);
		put(header, 52, 64 | 56 << 16);
		put(header, 56, count);

		int index = 0;
		if (dynamic)
		{
			String loader = arm64 ? "/lib/ld-linux-aarch64.so.1" : "/lib64/ld-linux-x86-64.so.2";
			int path = 64 + count * 56;
			segment(header, index++, PHDR, READ, 64, base + 64, count * 56);
			segment(header, index++, INTERP, READ, path, base + path, loader.length() + 1);
			string(header, path, loader);
		}

		//Keep the writable SJC descriptors separate from the executable methods.
		segment(header, index++, LOAD, READ | EXECUTE, 0, base, page);
		segment(header, index++, LOAD, READ | WRITE, page, base + page, page + code);
		segment(header, index++, LOAD, READ | EXECUTE, image + code, img.baseAddress + code, img.memBlockLen - code);

		if (dynamic)
			segment(header, index++, DYNAMIC, READ | WRITE, page, base + page, imports(header, base));

		segment(header, index, GNU_STACK, READ | WRITE, 0, 0, 0);

		if (arm64)
		{
			put(header, entry, 0x910003E9); //mov x9, sp
			put(header, entry + 4, 0x5800016A); //ldr x10, saved stack slot
			put(header, entry + 8, 0xF9000149); //str x9, [x10]
			put(header, entry + 12, 0x58000173); //ldr x19, class
			put(header, entry + 16, 0x58000190); //ldr x16, entry
			put(header, entry + 20, 0xD63F0200); //blr x16
			put(header, entry + 24, 0x52800000); //mov w0, #0
			put(header, entry + 28, 0xD2800BA8); //mov x8, #93
			put(header, entry + 32, 0xD4000001); //svc #0
			put(header, entry + 48, img.baseAddress - 8);
			put(header, entry + 56, img.startUnit);
			put(header, entry + 64, img.startCode);
		}
		else
		{
			//Save the initial stack pointer just before the image for argv and environ.
			header[entry] = 0x48;
			header[entry + 1] = (byte) 0x89;
			header[entry + 2] = 0x25; //mov [rip + displacement], rsp
			put(header, entry + 3, image - 8 - (entry + 7));
			header[entry + 7] = (byte) 0xBF; //mov edi, SJC class descriptor
			put(header, entry + 8, img.startUnit);
			header[entry + 12] = (byte) 0xE8; //call entry method
			put(header, entry + 13, img.startCode - (base + entry + 17));

			header[entry + 17] = 0x31;
			header[entry + 18] = (byte) 0xFF; //xor edi, edi
			header[entry + 19] = (byte) 0xB8;
			put(header, entry + 20, 60); //exit(0)
			header[entry + 24] = 0x0F;
			header[entry + 25] = 0x05;
		}

		if (!bin.open("OUT_LIN.O"))
			return false;

		boolean written = bin.write(header, 0, header.length) && img.appendImage(bin);
		bin.close();
		return written;
	}

	private void segment(byte[] header, int index, int type, int flags, int offset, int address, int size)
	{
		int pos = 64 + index * 56;
		put(header, pos, type);
		put(header, pos + 4, flags);
		put(header, pos + 8, offset);
		put(header, pos + 16, address);
		put(header, pos + 24, address);
		put(header, pos + 32, size);
		put(header, pos + 40, size);
		put(header, pos + 48, type == INTERP ? 1 : type == PHDR || type == DYNAMIC ? 8 : page);
	}

	private int imports(byte[] header, int base)
	{
		int strings = page + 0x100, symbols = page + 0x140, hash = page + 0x190, rela = page + 0x1B0;
		int libdl = strings + 1;
		int libc = string(header, libdl, "libdl.so.2");
		int open = string(header, libc, "libc.so.6");
		int lookup = string(header, open, "dlopen");
		int end = string(header, lookup, "dlsym");

		//The loader fills the two pointer slots before the saved stack pointer.
		function(header, symbols, rela, 1, open - strings, base + image - 24);
		function(header, symbols, rela, 2, lookup - strings, base + image - 16);

		//One SysV hash bucket links both imports. Symbol zero terminates the chain.
		put(header, hash, 1);
		put(header, hash + 4, 3);
		put(header, hash + 8, 1);
		put(header, hash + 16, 2);

		int offset = page;
		offset = tag(header, offset, 1, libdl - strings); //DT_NEEDED
		offset = tag(header, offset, 1, libc - strings);
		offset = tag(header, offset, 4, base + hash); //DT_HASH
		offset = tag(header, offset, 5, base + strings); //DT_STRTAB
		offset = tag(header, offset, 6, base + symbols); //DT_SYMTAB
		offset = tag(header, offset, 7, base + rela); //DT_RELA
		offset = tag(header, offset, 8, 48); //DT_RELASZ
		offset = tag(header, offset, 9, 24); //DT_RELAENT
		offset = tag(header, offset, 10, end - strings); //DT_STRSZ
		offset = tag(header, offset, 11, 24); //DT_SYMENT
		return offset + 16 - page; //DT_NULL
	}

	private void function(byte[] header, int symbols, int rela, int index, int name, int address)
	{
		int symbol = symbols + index * 24;
		put(header, symbol, name);
		header[symbol + 4] = 0x12; //STB_GLOBAL, STT_FUNC

		int offset = rela + (index - 1) * 24;
		put(header, offset, address);
		put(header, offset + 8, arm64 ? 1025 : 6); //R_AARCH64_GLOB_DAT or R_X86_64_GLOB_DAT
		put(header, offset + 12, index);
	}

	private static int tag(byte[] header, int offset, int type, int value)
	{
		put(header, offset, type);
		put(header, offset + 8, value);
		return offset + 16;
	}

	private static int string(byte[] data, int offset, String value)
	{
		for (int i = 0; i < value.length(); i++)
			data[offset++] = (byte) value.charAt(i);

		return offset + 1;
	}

	private static void put(byte[] data, int offset, int value)
	{
		for (int i = 0; i < 4; i++)
			data[offset + i] = (byte) (value >>> (i * 8));
	}
}

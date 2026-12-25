/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.output;

import sjc.memory.ImageContainer;
import sjc.osio.BinWriter;
import sjc.osio.OsIO;
import sjc.osio.TextPrinter;

/**
 * Static RISC-V executables for Linux and the QEMU virt machine.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class RISCVElf extends OutputFormat
{
	private static final int PAGE = 4096, RAM = 0x80000000, HEAP = 0x81000000, STACK = 0x82000000;
	private static final int LOAD = 1, GNU_STACK = 0x6474E551;
	private static final int READ = 4, WRITE = 2, EXECUTE = 1;
	public final boolean linux;
	private BinWriter bin;
	private TextPrinter out;
	private boolean rv64;

	public RISCVElf(boolean linux)
	{
		this.linux = linux;
	}

	@Override
	public boolean setParameter(String parm, TextPrinter v)
	{
		v.println("RISC-V ELF output takes no parameters");
		return false;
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
		int base = img.baseAddress - 2 * PAGE, code = img.codeImageOffset;

		if (compressed != null || img.memBlockLen < 32 || img.memBlock[29] != 8 && (linux || img.memBlock[29] != 4) ||
				(base & (PAGE - 1)) != 0 || code <= 0 || code >= img.memBlockLen || (code & (PAGE - 1)) != 0 ||
				img.startUnit < img.baseAddress || img.startUnit - img.baseAddress >= code ||
				img.startCode - img.baseAddress < code || img.startCode - img.baseAddress >= img.memBlockLen || (img.startCode & 3) != 0)
		{
			out.println("RISC-V ELF requires an uncompressed, page-aligned image");
			return false;
		}

		if (linux && (base < 0x10000 || img.baseAddress + img.memBlockLen < 0))
		{
			out.println("Invalid Linux RISC-V image address");
			return false;
		}

		if (!linux && (base != RAM || img.memBlockLen > HEAP - img.baseAddress))
		{
			out.println("The virt image must start at 0x80002000 and fit below the heap at 0x81000000");
			return false;
		}

		rv64 = img.memBlock[29] == 8;
		int entry = linux ? 0x140 : PAGE;
		byte[] header = new byte[linux ? 2 * PAGE : 3 * PAGE];
		put(header, 0, 0x464C457F);
		put(header, 4, rv64 ? 0x010102 : 0x010101);
		put(header, 16, 0x00F30002); //EM_RISCV, ET_EXEC
		put(header, 20, 1);
		put(header, 24, linux ? base + entry : base);
		put(header, rv64 ? 32 : 28, rv64 ? 64 : 52);
		put(header, rv64 ? 52 : 40, rv64 ? 64 | 56 << 16 : 52 | 32 << 16);
		put(header, rv64 ? 56 : 44, linux ? 4 : 1);

		if (linux)
		{
			put(header, 48, 4); //EF_RISCV_FLOAT_ABI_DOUBLE for LP64D callbacks
			segment(header, 0, LOAD, READ | EXECUTE, 0, base, PAGE);
			segment(header, 1, LOAD, READ | WRITE, PAGE, base + PAGE, PAGE + code);
			segment(header, 2, LOAD, READ | EXECUTE, header.length + code, img.baseAddress + code, img.memBlockLen - code);
			segment(header, 3, GNU_STACK, READ | WRITE, 0, 0, 0);
		}
		else
		{
			//The virt reset vector jumps directly to the first byte of RAM.
			segment(header, 0, LOAD, READ | WRITE | EXECUTE, entry, base, header.length - entry + img.memBlockLen);
		}

		startup(header, entry, img);

		if (!bin.open(linux ? "OUT_LIN.O" : "OUT_VIRT.ELF"))
			return false;

		try
		{
			return bin.write(header, 0, header.length) && img.appendImage(bin);
		}
		finally
		{
			bin.close();
		}
	}

	private void startup(byte[] header, int entry, ImageContainer img)
	{
		//Use unsigned word loads on RV64 for physical addresses above 2GB.
		int load = rv64 ? 0x0002E003 : 0x0002A003;
		put(header, entry, 0x00000297); //auipc t0, 0
		put(header, entry + 4, load | 18 << 7 | 64 << 20); //s2 = class
		put(header, entry + 8, load | 6 << 7 | 68 << 20); //t1 = method

		if (linux)
		{
			put(header, entry + 12, load | 7 << 7 | 72 << 20);
			put(header, entry + 16, 0x0023B023); //sd sp, 0(t2)
			put(header, entry + 20, 0x000300E7); //jalr ra, 0(t1)
			put(header, entry + 24, 0x00000513); //li a0, 0
			put(header, entry + 28, 0x05D00893); //li a7, 93
			put(header, entry + 32, 0x00000073); //ecall
		}
		else
		{
			put(header, entry + 12, 0x00051E63); //bnez a0, park secondary harts
			put(header, entry + 16, load | 2 << 7 | 72 << 20);
			put(header, entry + 20, 0x000300E7); //jalr ra, 0(t1)
			put(header, entry + 24, 0x001002B7); //virt test device
			put(header, entry + 28, 0x00005337); //li t1, 0x5555
			put(header, entry + 32, 0x55530313);
			put(header, entry + 36, 0x0062A023); //sw t1, 0(t0)
			put(header, entry + 40, 0x0000006F); //j .
		}

		put(header, entry + 64, img.startUnit);
		put(header, entry + 68, img.startCode);
		put(header, entry + 72, linux ? img.baseAddress - 8 : STACK);
	}

	private void segment(byte[] header, int index, int type, int flags, int offset, int address, int size)
	{
		int pos = rv64 ? 64 + index * 56 : 52 + index * 32;
		put(header, pos, type);
		put(header, pos + (rv64 ? 4 : 24), flags);
		put(header, pos + (rv64 ? 8 : 4), offset);
		put(header, pos + (rv64 ? 16 : 8), address);
		put(header, pos + (rv64 ? 24 : 12), address);
		put(header, pos + (rv64 ? 32 : 16), size);
		put(header, pos + (rv64 ? 40 : 20), size);
		put(header, pos + (rv64 ? 48 : 28), PAGE);
	}

	private static void put(byte[] data, int offset, int value)
	{
		for (int i = 0; i < 4; i++)
			data[offset + i] = (byte) (value >>> (i * 8));
	}
}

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
 * RP2350 RISC-V flash image for the Raspberry Pi Pico 2 boot ROM.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class Pico2 extends OutputFormat
{
	private static final int XIP = 0x10000000, RAM = 0x20000000, SIZE = 384 * 1024;
	private BinWriter bin;
	private TextPrinter out;

	@Override
	public boolean setParameter(String parm, TextPrinter v)
	{
		return false;
	}

	@Override
	public boolean checkParameter(OsIO io, TextPrinter v)
	{
		bin = io.getNewBinWriter();
		out = v;
		return true;
	}

	private void constant(ByteBuffer file, int reg, int value)
	{
		file.putInt((value + 0x800 & 0xFFFFF000) | reg << 7 | 0x37); //lui
		file.putInt(value << 20 | reg << 15 | reg << 7 | 0x13); //addi
	}

	private void entry(ByteBuffer file, ImageContainer image)
	{
		// IMAGE_DEF with RISC-V IMAGE_TYPE and an explicit PC and SP.
		file.putInt(0xFFFFDED3).putInt(0x11010142);
		file.putInt(0x00000344).putInt(XIP + 32).putInt(0x20082000);
		file.putInt(0x000004FF).putInt(0).putInt(0xAB123579);

		// The Java image contains writable objects. Copy it from XIP to SRAM.
		constant(file, 5, XIP + 256);
		constant(file, 6, RAM);
		constant(file, 7, XIP + 256 + (image.memBlockLen + 3 & ~3));
		file.putInt(0x0002AE03); //lw t3,0(t0)
		file.putInt(0x01C32023); //sw t3,0(t1)
		file.putInt(0x00428293); //addi t0,t0,4
		file.putInt(0x00430313); //addi t1,t1,4
		file.putInt(0xFE7298E3); //bne t0,t2,-16
		file.putInt(0x0000100F); //fence.i

		constant(file, 18, image.startUnit);
		file.putInt(0x00000993); //li s3,0
		constant(file, 5, image.startCode);
		file.putInt(0x000280E7); //jalr ra,t0,0
		file.putInt(0x0000006F); //j .
	}

	private ByteBuffer block(int flags, int address, int index, int count, int family)
	{
		ByteBuffer file = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0x0A324655).putInt(0x9E5D5157).putInt(flags).putInt(address);
		file.putInt(256).putInt(index).putInt(count).putInt(family);
		file.putInt(508, 0x0AB16F30);
		return file;
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || image.baseAddress != RAM || image.memBlockLen < 32 || image.memBlockLen > SIZE ||
				image.memBlock[29] != 4 || image.startUnit < RAM || image.startUnit >= RAM + image.memBlockLen ||
				image.startCode < RAM || image.startCode >= RAM + image.memBlockLen || (image.startCode & 3) != 0)
		{
			out.println("pico2 requires an uncompressed 32-bit image at 0x20000000 up to 384 KiB");
			return false;
		}

		if (!bin.open("OUT_PICO.UF2"))
			return false;

		try
		{
			// RP2350-E10 workaround used by picotool. This family has its own block numbering.
			ByteBuffer first = block(0xA000, 0x10FFFF00, 0, 2, 0xE48BFF57);
			for (int i = 0; i < 256; i++)
				first.put((byte) 0xEF);

			first.putInt(0x9957E304);

			if (!bin.write(first.array(), 0, 512))
				return false;

			int count = 1 + (image.memBlockLen + 255) / 256;
			for (int i = 0; i < count; i++)
			{
				ByteBuffer file = block(0x2000, XIP + i * 256, i, count, 0xE48BFF5A);

				if (i == 0)
					entry(file, image);
				else
				{
					int offset = (i - 1) * 256;
					file.put(image.memBlock, offset, Math.min(256, image.memBlockLen - offset));
				}

				if (!bin.write(file.array(), 0, 512))
					return false;
			}

			return true;
		}
		finally
		{
			bin.close();
		}
	}
}

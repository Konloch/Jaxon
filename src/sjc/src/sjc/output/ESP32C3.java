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
 * Single SRAM segment loaded by the ESP32-C3 ROM at flash offset zero.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class ESP32C3 extends OutputFormat
{
	public static final int BASE = 0x3FC80000, SIZE = 0x40000, BIAS = 0x700000;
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
		//Stop the ROM boot watchdog and enable automatic super watchdog feeding.
		file.putInt(0x600082B7); //lui t0,0x60008
		constant(file, 6, 0x50D83AA1);
		file.putInt(0x0A62A423); //sw t1,0xa8(t0)
		file.putInt(0x0802A823); //sw zero,0x90(t0)
		file.putInt(0x0A02A423); //sw zero,0xa8(t0)
		constant(file, 6, 0x8F1D312A);
		file.putInt(0x0A62A823); //sw t1,0xb0(t0)
		file.putInt(0x0AC2A303); //lw t1,0xac(t0)
		file.putInt(0x800003B7); //lui t2,0x80000
		file.putInt(0x00736333); //or t1,t1,t2
		file.putInt(0x0A62A623); //sw t1,0xac(t0)
		file.putInt(0x0A02A823); //sw zero,0xb0(t0)

		file.putInt(0x3FCCC137); //lui sp,0x3fccc
		constant(file, 18, image.startUnit);
		file.putInt(0x00000993); //li s3,0
		constant(file, 5, image.startCode + BIAS);
		file.putInt(0x000280E7); //jalr ra,t0,0
		file.putInt(0x0000006F); //j .
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || image.baseAddress != BASE || image.memBlockLen < 32 || image.memBlockLen > SIZE ||
				image.memBlock[29] != 4 || image.startUnit < BASE || image.startUnit >= BASE + image.memBlockLen ||
				image.startCode < BASE || image.startCode >= BASE + image.memBlockLen || (image.startCode & 3) != 0)
		{
			out.println("esp32-c3 requires an uncompressed 32-bit image at 0x3FC80000 up to 256 KiB");
			return false;
		}

		//Load through the instruction alias. Java data pointers use the same SRAM through DRAM.
		int offset = image.memBlockLen + 3 & ~3;
		ByteBuffer file = ByteBuffer.allocate(32 + offset + 128).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0x200201E9).putInt(BASE + BIAS + offset); //one segment, DIO, 4 MiB, 40 MHz
		file.putInt(0xEE).putInt(5); //default WP pin, ESP32-C3
		file.putInt(0xFFFF00).putInt(0); //all revisions, no appended digest
		file.putInt(BASE + BIAS).putInt(0);
		file.put(image.memBlock, 0, image.memBlockLen);
		file.position(32 + offset);
		entry(file, image);

		int size = file.position() - 32;
		if (size > SIZE)
		{
			out.println("esp32-c3 image including startup exceeds 256 KiB");
			return false;
		}
		file.putInt(28, size);

		byte[] data = file.array();
		int checksum = 0xEF;
		for (int i = 32; i < 32 + size; i++)
			checksum ^= data[i];

		int length = file.position() + 16 & ~15;
		data[length - 1] = (byte) checksum;

		if (!bin.open("OUT_ESP.BIN"))
			return false;

		try
		{
			return bin.write(data, 0, length);
		}
		finally
		{
			bin.close();
		}
	}
}

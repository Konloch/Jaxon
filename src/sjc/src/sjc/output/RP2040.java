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
 * Flash boot stage and UF2 blocks for the original Raspberry Pi Pico.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class RP2040 extends OutputFormat
{
	private static final int XIP = 0x10000000, RAM = 0x20000000, SIZE = 192 * 1024;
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

	private void entry(ByteBuffer file, ImageContainer image)
	{
		// The ROM runs boot2 at 0x20041F00. Look up 'CX' to enable basic XIP.
		file.putShort((short) 0xB672); //cpsid i
		file.putShort((short) 0x2214); //movs r2,#0x14
		file.putShort((short) 0x8810); //ldrh r0,[r2]
		file.putShort((short) 0x88D2); //ldrh r2,[r2,#6]
		file.putShort((short) 0x4908); //ldr r1,=0x5843
		file.putShort((short) 0x4790); //blx r2
		file.putShort((short) 0x4780); //blx r0

		// Copy the writable Java image to SRAM, then switch to our own stack.
		file.putShort((short) 0x4808); //ldr r0,=XIP+256
		file.putShort((short) 0x4908); //ldr r1,=RAM
		file.putShort((short) 0x4A09); //ldr r2,=end
		file.putShort((short) 0xC808); //ldmia r0!,{r3}
		file.putShort((short) 0xC108); //stmia r1!,{r3}
		file.putShort((short) 0x4291); //cmp r1,r2
		file.putShort((short) 0xD1FB); //bne copy
		file.putShort((short) 0x4807); //ldr r0,=stack
		file.putShort((short) 0x4685); //mov sp,r0
		file.putShort((short) 0x4D07); //ldr r5,=unit
		file.putShort((short) 0x2600); //movs r6,#0
		file.putShort((short) 0x4807); //ldr r0,=main
		file.putShort((short) 0x4780); //blx r0
		file.putShort((short) 0xE7FE); //b .
		file.putShort((short) 0);
		file.putInt(0x5843).putInt(XIP + 256).putInt(RAM);
		file.putInt(RAM + (image.memBlockLen + 3 & ~3));
		file.putInt(0x20041F00).putInt(image.startUnit).putInt(image.startCode | 1);

		int crc = -1;
		for (int i = 32; i < 32 + 252; i++)
		{
			crc ^= file.array()[i] << 24;
			for (int bit = 0; bit < 8; bit++)
				crc = crc < 0 ? crc << 1 ^ 0x04C11DB7 : crc << 1;
		}

		file.putInt(32 + 252, crc);
	}

	@Override
	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int originalLength)
	{
		if (compressed != null || image.baseAddress != RAM || image.memBlockLen < 32 || image.memBlockLen > SIZE ||
				image.memBlock[29] != 4 || image.startUnit < RAM || image.startUnit >= RAM + image.memBlockLen ||
				image.startCode < RAM || image.startCode >= RAM + image.memBlockLen || (image.startCode & 1) != 0)
		{
			out.println("rp2040 requires an uncompressed 32-bit image at 0x20000000 up to 192 KiB");
			return false;
		}

		if (!bin.open("OUT_PICO.UF2"))
			return false;

		try
		{
			int count = 1 + (image.memBlockLen + 255) / 256;
			for (int i = 0; i < count; i++)
			{
				ByteBuffer file = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN);
				file.putInt(0x0A324655).putInt(0x9E5D5157).putInt(0x2000).putInt(XIP + i * 256);
				file.putInt(256).putInt(i).putInt(count).putInt(0xE48BFF56);
				file.putInt(508, 0x0AB16F30);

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

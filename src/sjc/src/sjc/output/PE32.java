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
 * @date 12/10/2026
 */
public class PE32 extends OutputFormat
{
	private static final int SECTION = 0x1000, HEADER = 512, ENTRY = 0x3AA;
	private static final String[] KERNEL = {"GetStdHandle", "GetCommandLineW", "ExitProcess", "WriteFile",
			"ReadFile", "CreateFileA", "GetFileSize", "CloseHandle", "LoadLibraryA", "GetProcAddress",
			"VirtualAlloc", "VirtualFree"};
	private static final String[] SHELL = {"CommandLineToArgvW"};
	private BinWriter writer;
	private boolean gui;

	public boolean setParameter(String value, TextPrinter out)
	{
		if (!value.equals("console") && !value.equals("gui"))
			return false;

		gui = value.equals("gui");
		return true;
	}

	public boolean checkParameter(OsIO io, TextPrinter out)
	{
		writer = io.getNewBinWriter();
		return true;
	}

	public boolean writeOutput(ImageContainer image, ImageContainer compressed, int length)
	{
		int base = image.baseAddress - SECTION - HEADER;
		if (compressed != null || (base & 0xFFFF) != 0 || image.memBlockLen <= 0 || image.memBlockLen > 0xFFFF00)
			return false;

		int size = (image.memBlockLen + HEADER - 1) & -HEADER;
		ByteBuffer out = ByteBuffer.allocate(HEADER * 2).order(ByteOrder.LITTLE_ENDIAN);
		out.putShort((short) 0x5A4D);
		out.putInt(0x3C, 0x80);
		out.position(0x80);
		out.putInt(0x4550).putShort((short) 0x14C).putShort((short) 1);
		out.position(0x94);
		out.putShort((short) 224).putShort((short) 0x103);
		out.putShort((short) 0x10B).putShort((short) 0).putInt(size + HEADER);
		out.position(0xA8);
		out.putInt(SECTION + ENTRY - HEADER).putInt(SECTION).putInt(SECTION).putInt(base);
		out.putInt(4096).putInt(HEADER).putInt(4).putInt(0).putInt(4).putInt(0);
		out.putInt((SECTION + HEADER + size + 4095) & -4096).putInt(HEADER);
		out.putInt(0).putShort((short) (gui ? 2 : 3)).putShort((short) 0);
		out.putInt(0x100000).putInt(4096).putInt(0x100000).putInt(4096).putInt(0).putInt(16);
		out.putInt(0x100, SECTION + 0x50);
		out.putInt(0x104, 60);
		out.putInt(0x158, SECTION + 20);
		out.putInt(0x15C, 60);

		out.position(0x178);
		string(out, "sc_image");
		out.position(0x180);
		out.putInt(size + HEADER).putInt(SECTION).putInt(size + HEADER).putInt(HEADER);
		out.putInt(0x19C, 0xE0000020);

		// The runtime reads the handles and import addresses at fixed offsets before the SJC image.
		out.position(0x28C);
		imports(out, 0x250, 20, "KERNEL32.DLL", KERNEL);
		imports(out, 0x264, 72, "SHELL32.DLL", SHELL);
		if (out.position() > ENTRY)
			return false;

		out.position(ENTRY);
		int data = image.baseAddress - HEADER;
		for (int i = 0; i < 3; i++)
		{
			out.put((byte) 0x6A).put((byte) (-10 - i)); // push STD_*_HANDLE
			call(out, data + 20);
			out.put((byte) 0xA3).putInt(data + i * 4);
		}

		out.put((byte) 0x68).putInt(data + 16); // &argc
		call(out, data + 24); // GetCommandLineW
		out.put((byte) 0x50); // command line
		call(out, data + 72); // CommandLineToArgvW
		out.put((byte) 0xA3).putInt(data + 12); // argv
		out.put((byte) 0x8B).put((byte) 0x3D).putInt(image.baseAddress + 8); // SJC class context in EDI
		call(out, image.baseAddress + 12);
		out.put((byte) 0x31).put((byte) 0xC0).put((byte) 0xC3);

		if (!writer.open("OUT_WIN.EXE"))
			return false;

		boolean ok = writer.write(out.array(), 0, HEADER * 2) && image.appendImage(writer);
		if (ok && size > image.memBlockLen)
			ok = writer.write(new byte[HEADER], 0, size - image.memBlockLen);

		writer.close();
		return ok;
	}

	private static void imports(ByteBuffer out, int descriptor, int thunk, String dll, String[] names)
	{
		out.putInt(descriptor + 12, SECTION + out.position() - HEADER);
		out.putInt(descriptor + 16, SECTION + thunk);
		string(out, dll);

		for (String name : names)
		{
			if ((out.position() & 1) != 0)
				out.put((byte) 0);

			out.putInt(HEADER + thunk, SECTION + out.position() - HEADER);
			out.putShort((short) 0);
			string(out, name);
			thunk += 4;
		}
	}

	private static void string(ByteBuffer out, String value)
	{
		for (int i = 0; i < value.length(); i++)
			out.put((byte) value.charAt(i));

		out.put((byte) 0);
	}

	private static void call(ByteBuffer out, int address)
	{
		out.put((byte) 0xFF).put((byte) 0x15).putInt(address);
	}
}

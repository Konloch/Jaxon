/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import java.nio.charset.StandardCharsets;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WasmWriter
{
	final boolean wide;
	byte[] data = new byte[128];
	int size;
	private int savedLocal, savedAt, savedEnd;

	WasmWriter()
	{
		this(false);
	}

	WasmWriter(boolean wide)
	{
		this.wide = wide;
	}

	void write(int value)
	{
		if (size == data.length)
		{
			byte[] grown = new byte[size * 2];
			for (int i = 0; i < size; i++)
				grown[i] = data[i];

			data = grown;
		}

		data[size++] = (byte) value;
	}

	void write(byte[] bytes, int length)
	{
		for (int i = 0; i < length; i++)
			write(bytes[i]);
	}

	void text(String value)
	{
		byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
		write(bytes, bytes.length);
	}

	void name(String value)
	{
		byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
		unsigned(bytes.length);
		write(bytes, bytes.length);
	}

	void unsigned(int value)
	{
		while ((value & ~127) != 0)
		{
			write(value & 127 | 128);
			value >>>= 7;
		}

		write(value);
	}

	void constant(long value)
	{
		write(0x42);
		while (value < -64 || value >= 64)
		{
			write((int) value & 127 | 128);
			value >>= 7;
		}

		write((int) value & 127);
	}

	void integer(int value)
	{
		write(0x41);
		while (value < -64 || value >= 64)
		{
			write(value & 127 | 128);
			value >>= 7;
		}

		write(value & 127);
	}

	void instruction(int opcode, int index)
	{
		if (opcode == 0x20 && savedEnd != 0 && savedEnd == size && savedLocal == index)
		{
			data[savedAt] = 0x22;
			savedEnd = 0;
			return;
		}

		int start = size;
		write(opcode);
		unsigned(index);

		if (opcode == 0x21)
		{
			savedAt = start;
			savedLocal = index;
			savedEnd = size;
		}
	}

	void callBoundary()
	{
		// The linker inserts the actual call later, between adjacent local instructions.
		savedEnd = 0;
	}

	void pointer(long value)
	{
		if (wide)
			constant(value);
		else
			integer((int) value);
	}

	void addPointer()
	{
		write(wide ? 0x7C : 0x6A);
	}

	void nonzero()
	{
		if (wide)
		{
			write(0x50);
			write(0x45);
		}
	}

	void append(WasmWriter body)
	{
		unsigned(body.size);
		write(body.data, body.size);
	}

	void section(int id, WasmWriter body)
	{
		write(id);
		append(body);
	}

	void memory(int opcode)
	{
		write(opcode);
		write(0);
		write(0);
	}

	void stack(int offset)
	{
		if (offset == 0)
			return;

		if (offset < 0)
		{
			instruction(0x23, 0);
			pointer(-offset);
			write(wide ? 0x54 : 0x49);
			instruction(0x04, 0x40);
			write(0);
			write(0x0B);
		}

		instruction(0x23, 0);
		pointer(offset);
		addPointer();
		instruction(0x24, 0);
	}

	void reserve(int size)
	{
		stack(-size);
		instruction(0x23, 0);
	}

	void unpack(int type)
	{
		if (type != 8 && type != 9 && (!wide || type != -1))
			write(0xA7);

		if (type == 5)
			write(0xBE);
		else if (type == 9)
			write(0xBF);
	}

	void pack(int type)
	{
		if (type == 5)
			write(0xBC);
		else if (type == 9)
			write(0xBD);

		if (type != 8 && type != 9 && (!wide || type != -1))
			write(0xAC);
	}
}

/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.riscv;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSA;

/**
 * Little-endian RV32IM and RV64IM instruction encoding.
 *
 * @author Konloch
 * @date 12/21/2026
 */
abstract class Encoding extends SSA
{
	static final int PRIMARY = 10, LEFT = 12, RIGHT = 14, RESULT = 16, TEMP = 5;
	static final int UNIT = 18, INSTANCE = 19, COMPARE = 21, FUNCTION = 22;
	static final int STACK = 2, FRAME = 8, RETURN = 1;
	private static final int ADDRESS = 31;
	final boolean wide;

	Encoding(int size)
	{
		super(size);

		wide = size == 8;
	}

	abstract void load(Instruction i, int dst, int src, int type);
	abstract void store(Instruction i, int dst, int src, int type);

	final void emit(Instruction i, int word)
	{
		i.putInt(word);
	}

	final void op(Instruction i, int code, int dst, int left, int right)
	{
		emit(i, code | dst << 7 | left << 15 | right << 20);
	}

	final void imm(Instruction i, int code, int dst, int base, int value)
	{
		emit(i, code | dst << 7 | base << 15 | value << 20);
	}

	final int branch(int funct3, int left, int right, int distance)
	{
		if (distance < -4096 || distance >= 4096 || (distance & 3) != 0)
			fatalError("RISC-V branch out of range");

		return 0x63 | (distance >> 11 & 1) << 7 | (distance & 30) << 7 | funct3 << 12 |
				left << 15 | right << 20 | (distance & 0x7E0) << 20 | (distance & 0x1000) << 19;
	}

	final void move(Instruction i, int dst, int src)
	{
		if (dst != src)
			imm(i, 0x13, dst, src, 0);
	}

	final void constant(Instruction i, int dst, long value)
	{
		if (!wide)
			value = (int) value;

		if (value >= -2048 && value <= 2047)
		{
			imm(i, 0x13, dst, 0, (int) value);
			return;
		}

		// ADDI sign extends bit 11. Carry it into the upper part before shifting.
		int low = (int) value & 4095;
		if (value == (int) value)
		{
			emit(i, 0x37 | dst << 7 | ((int) value + 2048 & 0xFFFFF000));

			if (low != 0)
				imm(i, wide ? 0x1B : 0x13, dst, dst, low);

			return;
		}

		constant(i, dst, (value >> 12) + (low >> 11));
		imm(i, 0x1013, dst, dst, 12);

		if (low != 0)
			imm(i, 0x13, dst, dst, low);
	}

	final void address(Instruction i, int dst, int base, int off)
	{
		if (off >= -2048 && off <= 2047)
		{
			if (off != 0 || dst != base)
				imm(i, 0x13, dst, base, off);

			return;
		}

		constant(i, ADDRESS, off);
		op(i, 0x33, dst, base, ADDRESS);
	}

	private void memory(Instruction i, boolean store, int reg, int base, int off, int type)
	{
		if (off < -2048 || off > 2047)
		{
			address(i, ADDRESS, base, off);
			base = ADDRESS;
			off = 0;
		}

		int size = type == 1 ? 0 : type == 2 || type == 3 ? 1 : wide && (type < 0 || type == 8) ? 3 : 2;

		if (store)
			emit(i, 0x23 | (off & 31) << 7 | size << 12 | base << 15 | reg << 20 | (off & 0xFE0) << 20);
		else
			imm(i, 0x03 | (type == 3 ? 5 : size) << 12, reg, base, off);
	}

	final void read(Instruction i, int dst, int base, int off, int type)
	{
		if (type == -2 || type == 8 && !wide)
		{
			// Load the word that overwrites the base register last.
			int first = dst == base ? 1 : 0;
			memory(i, false, dst + first, base, off + first * relocBytes, type);
			memory(i, false, dst + 1 - first, base, off + (1 - first) * relocBytes, type);
			return;
		}

		memory(i, false, dst, base, off, type);
	}

	final void write(Instruction i, int src, int base, int off, int type)
	{
		memory(i, true, src, base, off, type);

		if (type == -2 || type == 8 && !wide)
			memory(i, true, src == 0 ? 0 : src + 1, base, off + relocBytes, type);
	}
}

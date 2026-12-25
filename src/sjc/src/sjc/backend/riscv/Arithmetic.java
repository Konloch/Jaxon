/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.riscv;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSADef;

/**
 * RV32IM and RV64IM integer operations. RV32 stores the low word first.
 *
 * @author Konloch
 * @date 12/21/2026
 */
abstract class Arithmetic extends Encoding
{
	private static final int ADD = 0x33, SUB = 0x40000033, SLTU = 0x3033;
	private static final int AND = 0x7033, OR = 0x6033, XOR = 0x4033;
	private static final int SLL = 0x1033, SRL = 0x5033, SRA = 0x40005033;
	private static final int MUL = 0x02000033, MULHU = 0x02003033, DIV = 0x02004033, REM = 0x02006033;
	private static final int SIGN = 6, COUNT = 7;

	Arithmetic(int size)
	{
		super(size);
	}

	final void convert(Instruction i, int dst, int type)
	{
		if (type == 1 || type == 2 || type == 3)
		{
			int shift = (wide ? 64 : 32) - (type == 1 ? 8 : 16);
			imm(i, 0x1013, dst, dst, shift);
			imm(i, type == 3 ? 0x5013 : 0x40005013, dst, dst, shift);
		}
		else if (wide && type == 4)
			imm(i, 0x1B, dst, dst, 0);
	}

	private void negate(Instruction i, int dst, int src)
	{
		op(i, SLTU, TEMP, 0, src);
		op(i, SUB, dst, 0, src);
		op(i, SUB, dst + 1, 0, src + 1);
		op(i, SUB, dst + 1, dst + 1, TEMP);
	}

	private void checkDivisor(Instruction i, int reg)
	{
		emit(i, branch(1, reg, 0, 8));
		emit(i, 0x00100073); //ebreak
	}

	private void divide(Instruction i)
	{
		op(i, OR, TEMP, RIGHT, RIGHT + 1);
		checkDivisor(i, TEMP);

		if (i.type == SSADef.I_DIV)
			op(i, XOR, SIGN, LEFT + 1, RIGHT + 1);
		else
			move(i, SIGN, LEFT + 1);

		emit(i, branch(5, LEFT + 1, 0, 20));
		negate(i, LEFT, LEFT);
		emit(i, branch(5, RIGHT + 1, 0, 20));
		negate(i, RIGHT, RIGHT);

		// Shift the dividend into the remainder one bit at a time.
		// Each consumed dividend bit makes room for one quotient bit.
		move(i, RESULT, 0);
		move(i, RESULT + 1, 0);
		constant(i, COUNT, 64);

		int start = i.size;
		imm(i, 0x1013, RESULT + 1, RESULT + 1, 1);
		imm(i, 0x5013, TEMP, RESULT, 31);
		op(i, OR, RESULT + 1, RESULT + 1, TEMP);
		imm(i, 0x1013, RESULT, RESULT, 1);
		imm(i, 0x5013, TEMP, LEFT + 1, 31);
		op(i, OR, RESULT, RESULT, TEMP);
		imm(i, 0x1013, LEFT + 1, LEFT + 1, 1);
		imm(i, 0x5013, TEMP, LEFT, 31);
		op(i, OR, LEFT + 1, LEFT + 1, TEMP);
		imm(i, 0x1013, LEFT, LEFT, 1);

		emit(i, branch(6, RIGHT + 1, RESULT + 1, 12));
		emit(i, branch(6, RESULT + 1, RIGHT + 1, 28));
		emit(i, branch(6, RESULT, RIGHT, 24));
		op(i, SLTU, TEMP, RESULT, RIGHT);
		op(i, SUB, RESULT, RESULT, RIGHT);
		op(i, SUB, RESULT + 1, RESULT + 1, RIGHT + 1);
		op(i, SUB, RESULT + 1, RESULT + 1, TEMP);
		imm(i, 0x13, LEFT, LEFT, 1);
		imm(i, 0x13, COUNT, COUNT, -1);
		emit(i, branch(1, COUNT, 0, start - i.size));

		if (i.type == SSADef.I_DIV)
		{
			move(i, RESULT, LEFT);
			move(i, RESULT + 1, LEFT + 1);
		}

		emit(i, branch(5, SIGN, 0, 20));
		negate(i, RESULT, RESULT);
	}

	private void shift(Instruction i, int operation)
	{
		boolean left = operation == SLL;
		int from = left ? 0 : 1, to = 1 - from;
		op(i, operation, RESULT + from, LEFT + from, RIGHT);
		op(i, left ? SLL : SRL, RESULT + to, LEFT + to, RIGHT);

		// Shift by 1 and then 31 - n to avoid wrapping 32 to 0.
		imm(i, left ? 0x5013 : 0x1013, TEMP, LEFT + from, 1);
		imm(i, 0x4013, COUNT, RIGHT, -1);
		op(i, left ? SRL : SLL, TEMP, TEMP, COUNT);
		op(i, OR, RESULT + to, RESULT + to, TEMP);
		imm(i, 0x7013, TEMP, RIGHT, 32);
		emit(i, branch(0, TEMP, 0, 12));
		move(i, RESULT + to, RESULT + from);

		if (operation == SRA)
			imm(i, 0x40005013, RESULT + from, LEFT + from, 31);
		else
			move(i, RESULT + from, 0);
	}

	private void binary(Instruction i, int operation)
	{
		int type = i.iPar1;
		boolean shifting = operation == SLL || operation == SRL || operation == SRA;
		load(i, RIGHT, i.reg2, shifting ? 4 : type);

		if (!wide && type == 8)
		{
			if (shifting)
				shift(i, operation);
			else if (operation == DIV || operation == REM)
				divide(i);
			else if (operation == MUL)
			{
				op(i, MUL, RESULT, LEFT, RIGHT);
				op(i, MULHU, RESULT + 1, LEFT, RIGHT);
				op(i, MUL, TEMP, LEFT + 1, RIGHT);
				op(i, ADD, RESULT + 1, RESULT + 1, TEMP);
				op(i, MUL, TEMP, LEFT, RIGHT + 1);
				op(i, ADD, RESULT + 1, RESULT + 1, TEMP);
			}
			else
			{
				op(i, operation, RESULT, LEFT, RIGHT);
				op(i, operation, RESULT + 1, LEFT + 1, RIGHT + 1);

				if (operation == ADD || operation == SUB)
				{
					if (operation == ADD)
						op(i, SLTU, TEMP, RESULT, LEFT);
					else
						op(i, SLTU, TEMP, LEFT, RIGHT);

					op(i, operation, RESULT + 1, RESULT + 1, TEMP);
				}
			}

			return;
		}

		if (operation == DIV || operation == REM)
			checkDivisor(i, RIGHT);

		if (wide && type >= 1 && type <= 4 && operation != AND && operation != OR && operation != XOR)
			operation |= 8; //RV64 word instruction

		op(i, operation, RESULT, LEFT, RIGHT);
	}

	private void increment(Instruction i, int type)
	{
		boolean increment = i.type == SSADef.I_INCmem;
		load(i, LEFT, i.reg0, -1);
		read(i, RESULT, LEFT, 0, type);

		if (!wide && type == 8)
		{
			if (!increment)
				imm(i, 0x3013, TEMP, RESULT, 1);

			address(i, RESULT, RESULT, increment ? 1 : -1);

			if (increment)
				imm(i, 0x3013, TEMP, RESULT, 1);

			op(i, increment ? ADD : SUB, RESULT + 1, RESULT + 1, TEMP);
		}
		else
			address(i, RESULT, RESULT, increment ? 1 : -1);

		write(i, RESULT, LEFT, 0, type);
	}

	final void arithmetic(Instruction i)
	{
		int type = i.type == SSADef.I_BINV ? 1 : i.iPar1;

		if (i.type == SSADef.I_INCmem || i.type == SSADef.I_DECmem)
		{
			increment(i, type);
			return;
		}

		load(i, LEFT, i.reg1, type);

		switch (i.type)
		{
			case SSADef.I_ADD:
				binary(i, ADD);
				break;
			case SSADef.I_SUB:
				binary(i, SUB);
				break;
			case SSADef.I_MUL:
				binary(i, MUL);
				break;
			case SSADef.I_DIV:
				binary(i, DIV);
				break;
			case SSADef.I_MOD:
				binary(i, REM);
				break;
			case SSADef.I_AND:
				binary(i, AND);
				break;
			case SSADef.I_OR:
				binary(i, OR);
				break;
			case SSADef.I_XOR:
				binary(i, XOR);
				break;
			case SSADef.I_SHL:
				binary(i, SLL);
				break;
			case SSADef.I_SHRL:
				binary(i, SRL);
				break;
			case SSADef.I_SHRA:
				binary(i, SRA);
				break;
			case SSADef.I_NEG:
				if (!wide && type == 8)
					negate(i, RESULT, LEFT);
				else
					op(i, wide && type == 4 ? SUB | 8 : SUB, RESULT, 0, LEFT);
				break;
			case SSADef.I_NOT:
				imm(i, 0x4013, RESULT, LEFT, -1);

				if (!wide && type == 8)
					imm(i, 0x4013, RESULT + 1, LEFT + 1, -1);
				break;
			case SSADef.I_BINV:
				imm(i, 0x4013, RESULT, LEFT, 1);
				break;
			default:
				fatalError("Unknown RISC-V arithmetic operation");
				return;
		}

		if (type >= 1 && type <= 3)
			convert(i, RESULT, type);

		store(i, i.reg0, RESULT, type);
	}
}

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
import sjc.compbase.Ops;

/**
 * Integer comparisons, PC-relative branches and Java exception frames.
 *
 * @author Konloch
 * @date 12/21/2026
 */
abstract class ControlFlow extends FloatingPoint
{
	private static final int SLT = 0x2033, SLTU = 0x3033, SUB = 0x40000033;

	ControlFlow(int size)
	{
		super(size);
	}

	private void compare(Instruction i, int test, int left, int right)
	{
		// Produce -1, 0 or 1 without overflowing on opposite signs.
		op(i, test, RESULT, right, left);
		op(i, test, TEMP, left, right);
		op(i, SUB, COMPARE, RESULT, TEMP);
	}

	final void compare(Instruction i)
	{
		int type = i.iPar1;

		load(i, LEFT, i.reg0, type);
		load(i, RIGHT, i.reg1, type);
		int test = i.iPar2 == Ops.C_BO ? SLTU : SLT;

		if (!wide && type == 8)
		{
			compare(i, SLTU, LEFT, RIGHT);
			emit(i, branch(0, LEFT + 1, RIGHT + 1, 16));
			compare(i, test, LEFT + 1, RIGHT + 1);
		}
		else
			compare(i, test, LEFT, RIGHT);
	}

	final void jump(Instruction i)
	{
		// Skip the AUIPC/JALR pair when the condition is false.
		switch (i.iPar1)
		{
			case SSADef.CC_AL:
				break;
			case SSADef.CC_LW:
			case SSADef.CC_BO:
				emit(i, branch(5, COMPARE, 0, 12));
				break;
			case SSADef.CC_GE:
				emit(i, branch(4, COMPARE, 0, 12));
				break;
			case SSADef.CC_LE:
				emit(i, branch(4, 0, COMPARE, 12));
				break;
			case SSADef.CC_GT:
				emit(i, branch(5, 0, COMPARE, 12));
				break;
			case SSADef.CC_EQ:
				emit(i, branch(1, COMPARE, 0, 12));
				break;
			case SSADef.CC_NE:
				emit(i, branch(0, COMPARE, 0, 12));
				break;
			default:
				fatalError("Unsupported RISC-V branch");
		}

		emit(i, 0);
		emit(i, 0);
	}

	final void throwFrame(Instruction i)
	{
		if (i.type != SSADef.I_TFRESET)
		{
			emit(i, 0);
			emit(i, 0);
		}

		address(i, RIGHT, FRAME, i.iPar1);

		if (i.type == SSADef.I_TFUPD2)
		{
			write(i, RESULT, RIGHT, relocBytes, -1);
			return;
		}

		load(i, LEFT, i.reg0, -1);

		if (i.type == SSADef.I_TFRESET)
		{
			read(i, RESULT, RIGHT, 0, -1);
			write(i, RESULT, LEFT, 0, -1);
			return;
		}

		read(i, TEMP, LEFT, 0, -1);
		write(i, TEMP, RIGHT, 0, -1);
		write(i, RESULT, RIGHT, relocBytes, -1);
		write(i, UNIT, RIGHT, relocBytes * 2, -1);
		write(i, INSTANCE, RIGHT, relocBytes * 3, -1);
		write(i, FRAME, RIGHT, relocBytes * 4, -1);
		write(i, STACK, RIGHT, relocBytes * 5, -1);
		write(i, 0, RIGHT, relocBytes * 6, -1);
		write(i, RIGHT, LEFT, 0, -1);
	}

	final void patch(Instruction first)
	{
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type != SSADef.I_JUMP && i.type != SSADef.I_TFBUILD && i.type != SSADef.I_TFUPD2)
				continue;

			boolean jump = i.type == SSADef.I_JUMP;
			int offset = jump ? i.size - 8 : 0;
			int distance = i.jDest.iPar3 - i.iPar3 - offset;
			i.replaceInt(offset, 0x17 | RESULT << 7 | (distance + 2048 & 0xFFFFF000));
			i.replaceInt(offset + 4, (jump ? 0x67 : 0x13 | RESULT << 7) | RESULT << 15 | distance << 20);
		}
	}
}

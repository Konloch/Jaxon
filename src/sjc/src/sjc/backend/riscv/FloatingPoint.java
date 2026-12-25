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
import sjc.compbase.Modifier;
import sjc.compbase.Mthd;
import sjc.compbase.Ops;
import sjc.compbase.StdTypes;
import sjc.compbase.Unit;

/**
 * Software floating point for machines without the F and D extensions.
 *
 * @author Konloch
 * @date 12/21/2026
 */
abstract class FloatingPoint extends Arithmetic
{
	private static final int INVERT_FLOAT = 0x100;
	private Mthd binary, conversion;

	FloatingPoint(int size)
	{
		super(size);
	}

	public void setSoftFloat(Unit unit)
	{
		for (Mthd method = unit.mthds; method != null; method = method.nextMthd)
		{
			if (method.name == null || (method.modifier & Modifier.M_STAT) == 0 || method.retRegType != StdTypes.T_LONG)
				continue;

			if (method.name.equals("binary") && method.parCnt == 4)
				binary = method;
			else if (method.name.equals("convert") && method.parCnt == 3)
				conversion = method;
		}
	}

	@Override
	public int comparisonCondition(int type, int condition, boolean jumpOnTrue)
	{
		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
			return jumpOnTrue ? condition : condition | INVERT_FLOAT;

		return super.comparisonCondition(type, condition, jumpOnTrue);
	}

	@Override
	public int genComp(int left, int right, int type, int condition)
	{
		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
		{
			super.genComp(left, right, type, condition & ~INVERT_FLOAT);
			return (condition & INVERT_FLOAT) != 0 ? Ops.C_EQ : Ops.C_NE;
		}

		return super.genComp(left, right, type, condition);
	}

	final boolean floating(int type)
	{
		return type == 5 || type == 9;
	}

	private void operand(Instruction i, int reg, int type, int offset)
	{
		load(i, LEFT, reg, floating(type) ? type - 1 : type);

		if (type <= 5)
		{
			if (!wide)
			{
				if (type == 5)
					move(i, LEFT + 1, 0);
				else
					imm(i, 0x5013, LEFT + 1, LEFT, 0x41F);
			}
			else if (type == 5)
			{
				imm(i, 0x1013, LEFT, LEFT, 32);
				imm(i, 0x5013, LEFT, LEFT, 32);
			}
		}

		write(i, LEFT, STACK, offset, 8);
	}

	private void helper(Instruction i, Mthd target, int first, int second)
	{
		if (target == null)
		{
			fatalError("RISC-V floating point requires rte.SoftFloat");
			return;
		}

		target.modifier |= Modifier.M_NDCODE;
		target.markCalls();

		// The SSA instruction hides a call. Preserve the live Java result and context.
		int slot = wide ? 16 : 32;
		boolean convert = i.type == SSADef.I_CONV;
		int args = 32 + (convert ? slot : 2 * slot);

		address(i, STACK, STACK, -args - 4 * relocBytes);
		write(i, PRIMARY, STACK, args, -2);
		write(i, UNIT, STACK, args + 2 * relocBytes, -2);

		if (convert)
			operand(i, i.reg1, i.iPar2, 32);
		else
		{
			boolean cmp = i.type == SSADef.I_CMP;
			operand(i, cmp ? i.reg0 : i.reg1, i.iPar1, 32 + slot);
			operand(i, cmp ? i.reg1 : i.reg2, i.iPar1, 32);
		}

		constant(i, LEFT, first);
		write(i, LEFT, STACK, 16, -1);
		constant(i, LEFT, second);
		write(i, LEFT, STACK, 0, -1);

		i.refMthd = target;
		addToCodeRefFixupList(i, i.size);
		emit(i, 0);
		emit(i, 0);

		move(i, RESULT, PRIMARY);

		if (!wide)
			move(i, RESULT + 1, PRIMARY + 1);

		read(i, PRIMARY, STACK, 0, -2);
		read(i, UNIT, STACK, 2 * relocBytes, -2);
		address(i, STACK, STACK, 4 * relocBytes);
	}

	final void floatConvert(Instruction i)
	{
		int to = i.iPar1, from = i.iPar2;
		helper(i, conversion, from < 4 ? 4 : from, to < 4 ? 4 : to);

		if (floating(to))
			to--;

		convert(i, RESULT, to);
		store(i, i.reg0, RESULT, to);
	}

	private void floatCompare(Instruction i)
	{
		// The helper returns -1, 0, 1 or 2 (unordered). Only != accepts unordered.
		switch (i.iPar2)
		{
			case Ops.C_EQ:
				imm(i, 0x3013, COMPARE, RESULT, 1);
				break;
			case Ops.C_NE:
				op(i, 0x3033, COMPARE, 0, RESULT);
				break;
			case Ops.C_LW:
				imm(i, 0x2013, COMPARE, RESULT, 0);
				break;
			case Ops.C_LE:
				imm(i, 0x2013, COMPARE, RESULT, 1);
				break;
			case Ops.C_GE:
				imm(i, 0x3013, COMPARE, RESULT, 2);
				break;
			case Ops.C_GT:
				imm(i, 0x4013, COMPARE, RESULT, 1);
				imm(i, 0x3013, COMPARE, COMPARE, 1);
				break;
			default:
				fatalError("Invalid RISC-V floating-point comparison");
		}
	}

	final boolean floatingOp(Instruction i)
	{
		int type = i.iPar1 - 1;
		int operation;

		switch (i.type)
		{
			case SSADef.I_ADD:
				operation = 0;
				break;
			case SSADef.I_SUB:
				operation = 1;
				break;
			case SSADef.I_MUL:
				operation = 2;
				break;
			case SSADef.I_DIV:
				operation = 3;
				break;
			case SSADef.I_MOD:
				operation = 4;
				break;
			case SSADef.I_CMP:
				operation = 5;
				break;
			case SSADef.I_NEG:
				int sign = type == 8 && !wide ? RESULT + 1 : RESULT;
				load(i, RESULT, i.reg1, type);
				constant(i, TEMP, type == 8 && wide ? 0x8000000000000000L : 0x80000000);
				op(i, 0x4033, sign, sign, TEMP);
				store(i, i.reg0, RESULT, type);
				return true;
			default:
				return false;
		}

		helper(i, binary, operation, type * 8);

		if (i.type == SSADef.I_CMP)
			floatCompare(i);
		else
		{
			convert(i, RESULT, type);
			store(i, i.reg0, RESULT, type);
		}

		return true;
	}
}

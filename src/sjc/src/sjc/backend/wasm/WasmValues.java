/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import sjc.backend.Architecture;
import sjc.backend.Instruction;
import sjc.backend.ssa.SSADef;

/**
 * Simplify integer temporaries within a straight-line sequence of SSA instructions.
 *
 * @author Konloch
 */
final class WasmValues
{
	static void optimize(Instruction first, int registers)
	{
		if (registers < SSADef.R_GPRS)
			return;

		Instruction[] values = new Instruction[registers + 1];
		Instruction[] expressions = new Instruction[registers + 1];
		boolean[] integers = new boolean[registers + 1];
		boolean[] used = new boolean[registers + 1];
		int barrier = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.iPar3 != 0 || i.isDest)
				barrier = i.instrNr;

			if (i.type == SSADef.I_ALLOCREG)
			{
				integers[i.reg0] = i.iPar1 == 4;
				continue;
			}

			if (i.type == SSADef.I_KILLREG)
			{
				Instruction value = values[i.reg0];

				// Kill only unused, non-trapping definitions. Loads still observe memory.
				if (value != null && value.instrNr > barrier && !used[i.reg0] && value.type != SSADef.I_LOADval)
				{
					value.type = Architecture.I_NONE;
					value.reg0 = value.reg1 = value.reg2 = 0;
					value.iPar1 = value.iPar2 = 0;
				}

				values[i.reg0] = null;
				continue;
			}

			if (i.type == Architecture.I_NONE || i.type == SSADef.I_FLOWHINT)
				continue;

			if (i.iPar1 != 4 || !integers[i.reg0] || i.type != SSADef.I_LOADim_i && i.type != SSADef.I_LOADval &&
					i.type != SSADef.I_COPY && !binary(i.type))
			{
				barrier = i.instrNr;
				continue;
			}

			if (i.type == SSADef.I_COPY || binary(i.type))
			{
				i.reg1 = source(values, i.reg1, barrier);
				i.reg2 = source(values, i.reg2, barrier);
				Instruction left = values[i.reg1], right = values[i.reg2];

				if (constant(left, barrier) && (i.type == SSADef.I_COPY || constant(right, barrier)))
				{
					i.iPar2 = i.type == SSADef.I_COPY ? left.iPar2 : calculate(i.type, left.iPar2, right.iPar2);
					i.type = SSADef.I_LOADim_i;
					i.reg1 = i.reg2 = 0;
				}
				else if (i.type != SSADef.I_COPY && left != null && right != null &&
						left.instrNr > barrier && right.instrNr > barrier)
				{
					// The earlier result and both operand definitions must still be live.
					Instruction prior = expressions[i.reg1];

					if (prior != null && prior.type == i.type && prior.reg2 == i.reg2 && values[prior.reg0] == prior &&
							left.instrNr < prior.instrNr && right.instrNr < prior.instrNr)
					{
						i.type = SSADef.I_COPY;
						i.reg1 = prior.reg0;
						i.reg2 = 0;
					}
					else
						expressions[i.reg1] = i;
				}
			}

			used[i.reg1] = used[i.reg2] = true;
			values[i.reg0] = i;
			used[i.reg0] = false;
		}
	}

	private static int source(Instruction[] values, int reg, int barrier)
	{
		Instruction copy = values[reg];

		if (copy == null || copy.type != SSADef.I_COPY || copy.instrNr <= barrier)
			return reg;

		Instruction value = values[copy.reg1];

		if (value == null || value.instrNr <= barrier || value.instrNr >= copy.instrNr)
			return reg;

		return copy.reg1;
	}

	private static boolean constant(Instruction i, int barrier)
	{
		return i != null && i.type == SSADef.I_LOADim_i && i.instrNr > barrier;
	}

	private static boolean binary(int type)
	{
		return type >= SSADef.I_AND && type <= SSADef.I_MUL || type >= SSADef.I_SHL && type <= SSADef.I_SHRA;
	}

	private static int calculate(int type, int left, int right)
	{
		switch (type)
		{
			case SSADef.I_AND:
				return left & right;
			case SSADef.I_XOR:
				return left ^ right;
			case SSADef.I_OR:
				return left | right;
			case SSADef.I_ADD:
				return left + right;
			case SSADef.I_SUB:
				return left - right;
			case SSADef.I_MUL:
				return left * right;
			case SSADef.I_SHL:
				return left << right;
			case SSADef.I_SHRL:
				return left >>> right;
			default:
				return left >> right;
		}
	}
}

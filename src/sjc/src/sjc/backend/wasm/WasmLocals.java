/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSADef;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WasmLocals
{
	private static final int I64 = 0, I32 = 1, F32 = 2, F64 = 3;
	private final int[] types, indices;
	private final int[] sizes = new int[4];
	private final boolean wide;

	WasmLocals(Instruction first, int registers, boolean wide, boolean enabled)
	{
		this.wide = wide;
		types = new int[registers + 1];
		indices = new int[registers + 1];

		if (!enabled)
		{
			sizes[I64] = registers - SSADef.R_PRIR;
			for (int reg = 1; reg <= registers; reg++)
				indices[reg] = reg;

			return;
		}

		// A temporary may change representation in place. Keep conflicting definitions as raw bits.
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.reg0 < SSADef.R_GPRS)
				continue;

			if (i.type == SSADef.I_ALLOCREG)
				types[i.reg0] = storage(i.iPar1);
			else if (defines(i) && types[i.reg0] != storage(i.iPar1))
				types[i.reg0] = I64;
			else if (i.type == SSADef.I_MOVEMAP || i.type == SSADef.I_CALLind ||
					wide && (i.type == SSADef.I_LOADaddr || i.type == SSADef.I_LOADim_p || i.type == SSADef.I_DEREF))
				types[i.reg0] = I64;
		}

		// SSA allocates and releases registers in stack order. A conditional kill only ends one path.
		int[] live = new int[4];
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_ALLOCREG)
			{
				int type = types[i.reg0];
				indices[i.reg0] = ++live[type];

				if (live[type] > sizes[type])
					sizes[type] = live[type];
			}
			else if (i.type == SSADef.I_KILLREG)
				live[types[i.reg0]]--;
		}

		// Keep the ABI registers at their original indices. Interface maps have method lifetime.
		for (int reg = 1; reg < SSADef.R_GPRS; reg++)
			indices[reg] = reg;

		for (int reg = SSADef.R_GPRS; reg <= registers; reg++)
			if (indices[reg] == 0)
				indices[reg] = ++sizes[I64];

		int[] offsets = new int[4];
		offsets[I64] = SSADef.R_PRIR;
		for (int type = I32; type <= F64; type++)
			offsets[type] = offsets[type - 1] + sizes[type - 1];

		for (int reg = SSADef.R_GPRS; reg <= registers; reg++)
			indices[reg] += offsets[types[reg]];
	}

	private boolean defines(Instruction i)
	{
		switch (i.type)
		{
			case SSADef.I_LOADim_i:
			case SSADef.I_LOADim_l:
			case SSADef.I_LOADnp:
			case SSADef.I_LOADval:
			case SSADef.I_COPY:
			case SSADef.I_CONV:
			case SSADef.I_POP:
			case SSADef.I_ADD:
			case SSADef.I_SUB:
			case SSADef.I_MUL:
			case SSADef.I_DIV:
			case SSADef.I_MOD:
			case SSADef.I_AND:
			case SSADef.I_OR:
			case SSADef.I_XOR:
			case SSADef.I_SHL:
			case SSADef.I_SHRA:
			case SSADef.I_SHRL:
			case SSADef.I_NEG:
			case SSADef.I_NOT:
				return true;
		}

		return false;
	}

	private int storage(int type)
	{
		if (type == 5)
			return F32;

		if (type == 9)
			return F64;

		return type == 8 || type == -2 || type == -1 && wide ? I64 : I32;
	}

	int count()
	{
		return SSADef.R_GPRS + sizes[I64] + sizes[I32] + sizes[F32] + sizes[F64];
	}

	int index(int register)
	{
		return indices[register];
	}

	boolean forward(Instruction load, int index)
	{
		int reg = load.reg0;

		if (reg < SSADef.R_GPRS || types[reg] != storage(load.iPar1))
			return false;

		// The frame local can represent this read until the temporary dies in the same block.
		Instruction i = load.next;
		for (int n = 0; n < 16 && i != null; n++, i = i.next)
		{
			if (i.isDest || i.iPar3 != 0)
				return false;

			if (i.type == SSADef.I_KILLREG && i.reg0 == reg)
			{
				indices[reg] = index;
				return true;
			}

			if (i.type == SSADef.I_CMP || i.type == SSADef.I_BOUND)
				continue;

			if (i.reg0 == reg || i.type != SSADef.I_ALLOCREG && i.type != SSADef.I_KILLREG &&
					i.type != SSADef.I_LOADaddr && i.type != SSADef.I_LOADval && !defines(i))
				return false;
		}

		return false;
	}

	void declare(WasmWriter body, int frameGroups)
	{
		int groups = frameGroups + 2;
		for (int type = I32; type <= F64; type++)
			if (sizes[type] != 0)
				groups++;

		body.unsigned(groups);
		body.write(1);
		body.write(0x7F);
		body.unsigned(SSADef.R_PRIR + sizes[I64]);
		body.write(0x7E);

		for (int type = I32; type <= F64; type++)
		{
			if (sizes[type] == 0)
				continue;

			body.unsigned(sizes[type]);
			body.write(type == I32 ? 0x7F : type == F32 ? 0x7D : 0x7C);
		}
	}

	void get(WasmWriter body, int register, int type)
	{
		body.instruction(0x20, indices[register]);
		convert(body, types[register], type == -2 ? I32 : storage(type));
	}

	void set(WasmWriter body, int register, int type)
	{
		convert(body, type == -2 ? I32 : storage(type), types[register]);
		body.instruction(0x21, indices[register]);
	}

	private void convert(WasmWriter body, int from, int to)
	{
		if (from == to)
			return;

		if (from == F32 || from == F64)
			body.write(from == F32 ? 0xBC : 0xBD);

		if (from == I32 || from == F32)
		{
			if (to == I64 || to == F64)
				body.write(0xAC);
		}
		else if (to == I32 || to == F32)
			body.write(0xA7);

		if (to == F32 || to == F64)
			body.write(to == F32 ? 0xBE : 0xBF);
	}

	void constant(WasmWriter body, int register, long value)
	{
		writeConstant(body, types[register], value);
		body.instruction(0x21, indices[register]);
	}

	void literal(WasmWriter body, int type, long value)
	{
		writeConstant(body, storage(type), value);
	}

	private void writeConstant(WasmWriter body, int type, long value)
	{
		if (type == I32)
			body.integer((int) value);
		else if (type == I64)
			body.constant(value);
		else
		{
			// Wasm float immediates carry the exact little-endian Java bit pattern.
			body.write(type == F32 ? 0x43 : 0x44);

			int bytes = type == F32 ? 4 : 8;
			for (int i = 0; i < bytes; i++)
				body.write((int) (value >>> (i * 8)));
		}
	}
}

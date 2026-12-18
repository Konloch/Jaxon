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
 * Keep private stack slots in typed Wasm locals for the lifetime of the invocation.
 *
 * @author Konloch
 * @date 12/17/2026
 */
final class WasmFrame
{
	private static final int BLOCKED = -1, TAIL = -2;
	private int[] addresses, types, indices;
	private final int[] sizes = new int[4];
	private int firstLocal, variables, count;

	WasmFrame(Instruction first, boolean wide)
	{
		int registers = SSADef.R_PRIR, parameters = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_ENTER)
			{
				variables = i.iPar1;
				parameters = i.iPar2;
			}
			else if (i.type == SSADef.I_ALLOCREG && i.reg0 > registers)
				registers = i.reg0;
			else if (i.type == SSADef.I_TFBUILD || i.type == SSADef.I_ENTERINL || i.type == SSADef.I_INLINE)
				return;
		}

		int bytes = variables + parameters;

		if (bytes <= 0 || bytes > 65536 || (bytes & 3) != 0)
			return;

		// SSA allocates a distinct virtual register for every address. Zero means no frame address.
		addresses = new int[registers + 1];
		types = new int[bytes >> 2];
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_LOADaddr && i.reg1 == SSADef.R_BASE)
			{
				int position = variables + i.iPar1;

				if (position < 0 || position >= bytes || (position & 3) != 0 ||
						i.reg0 < SSADef.R_GPRS || addresses[i.reg0] != 0)
					return;

				addresses[i.reg0] = (position >> 2) + 1;
			}
			else if (i.reg0 == SSADef.R_BASE || i.reg1 == SSADef.R_BASE || i.reg2 == SSADef.R_BASE)
				return;
		}

		// An address passed to another method, copied or used in arithmetic can alias the entire frame.
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_ALLOCREG || i.type == SSADef.I_KILLREG || i.type == SSADef.I_KILLOJMP ||
					i.type == SSADef.I_SAVE || i.type == SSADef.I_REST || i.type == SSADef.I_REGRANGE ||
					i.type == SSADef.I_LOADaddr && i.reg1 == SSADef.R_BASE)
				continue;

			int address = addresses[i.reg0], source = addresses[i.reg1];

			if (addresses[i.reg2] != 0 || source != 0 && i.type != SSADef.I_LOADval ||
					address != 0 && i.type != SSADef.I_ASSIGN && i.type != SSADef.I_INCmem && i.type != SSADef.I_DECmem)
				return;

			if (address == 0 && source == 0)
				continue;

			int slot = (address != 0 ? address : source) - 1;
			int type = i.iPar1;
			int width = type == -2 ? (wide ? 4 : 2) : type == 8 || type == 9 || type == -1 && wide ? 2 : 1;

			if (slot + width > types.length || types[slot] == TAIL)
				return;

			// Keep narrow stores, interface pairs and overlapping storage in linear memory.
			int local = type == -1 ? (wide ? 0x7E : 0x7F) : type == 4 ? 0x7F : type == 5 ? 0x7D :
					type == 8 ? 0x7E : type == 9 ? 0x7C : BLOCKED;

			if (types[slot] != 0 && types[slot] != local)
				local = BLOCKED;

			types[slot] = local;
			for (int part = 1; part < width; part++)
			{
				if (types[slot + part] != 0 && types[slot + part] != TAIL)
					return;

				types[slot + part] = TAIL;
			}
		}

		// Group the promoted slots by their native Wasm representation.
		indices = new int[types.length];
		for (int type = 0x7C; type <= 0x7F; type++)
		{
			for (int slot = 0; slot < types.length; slot++)
			{
				if (types[slot] != type)
					continue;

				indices[slot] = count++;
				sizes[type - 0x7C]++;
			}
		}
	}

	int count()
	{
		return count;
	}

	int parameter(int register)
	{
		if (count == 0)
			return -1;

		int slot = addresses[register] - 1;

		if (slot < (variables >> 2) || types[slot] != 0x7F)
			return -1;

		return indices[slot];
	}

	int groups()
	{
		int groups = 0;
		for (int i = 0; i < sizes.length; i++)
			if (sizes[i] != 0)
				groups++;

		return groups;
	}

	void declare(WasmWriter body)
	{
		for (int i = 0; i < sizes.length; i++)
		{
			if (sizes[i] == 0)
				continue;

			body.unsigned(sizes[i]);
			body.write(0x7C + i);
		}
	}

	void initialize(WasmWriter body, int firstLocal)
	{
		this.firstLocal = firstLocal;

		if (count == 0)
			return;

		// Arguments are already on the caller's stack. The callee still pops them in I_LEAVE.
		for (int slot = variables >> 2; slot < types.length; slot++)
		{
			if (types[slot] <= 0)
				continue;

			body.instruction(0x20, SSADef.R_BASE);
			body.unpack(-1);
			body.instruction(0x28 + 0x7F - types[slot], 0);
			body.unsigned((slot << 2) - variables);
			body.instruction(0x21, firstLocal + indices[slot]);
		}
	}

	boolean lower(WasmWriter body, Instruction i, WasmLocals locals)
	{
		if (count == 0)
			return false;

		int register = i.type == SSADef.I_LOADval ? i.reg1 : i.reg0;
		int slot = addresses[register] - 1;

		if (slot < 0 || types[slot] <= 0)
			return false;

		int index = firstLocal + indices[slot];

		switch (i.type)
		{
			case SSADef.I_LOADaddr:
				return true;
			case SSADef.I_LOADval:
				if (locals.forward(i, index))
					return true;

				body.instruction(0x20, index);
				locals.set(body, i.reg0, i.iPar1);
				return true;
			case SSADef.I_ASSIGN:
				locals.get(body, i.reg1, i.iPar1);
				body.instruction(0x21, index);
				return true;
			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				body.instruction(0x20, index);

				if (i.iPar1 == 8)
					body.constant(1);
				else
					body.integer(1);

				body.write((i.iPar1 == 8 ? 0x7C : 0x6A) + (i.type == SSADef.I_INCmem ? 0 : 1));
				body.instruction(0x21, index);
				return true;
		}

		return false;
	}
}

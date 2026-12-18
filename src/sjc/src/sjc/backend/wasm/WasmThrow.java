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
 * Each invocation owns its handler chain. Only the exception crosses Wasm calls.
 *
 * @author Konloch
 * @date 12/17/2026
 */
class WasmThrow
{
	// SJC reserves seven pointer-sized slots. The dispatch label stays an i32.
	private static final int PREVIOUS = 0, HANDLER = 1, CLASS = 2, INSTANCE = 3, STACK = 5, EXCEPTION = 6;

	private static void address(WasmWriter body, int offset)
	{
		body.instruction(0x20, SSADef.R_BASE);
		body.unpack(-1);
		body.pointer(offset);
		body.addPointer();
	}

	private static void frame(WasmWriter body)
	{
		body.instruction(0x20, SSADef.R_STCK);
		body.unpack(-1);
	}

	private static void store(WasmWriter body, int slot)
	{
		if (body.wide && slot != HANDLER)
			body.instruction(0x37, 3);
		else
			body.instruction(0x36, 2);

		body.unsigned(slot * (body.wide ? 8 : 4));
	}

	private static void load(WasmWriter body, int slot)
	{
		frame(body);

		if (body.wide && slot != HANDLER)
			body.instruction(0x29, 3);
		else
			body.instruction(0x28, 2);

		body.unsigned(slot * (body.wide ? 8 : 4));
	}

	private static void saveRegister(WasmWriter body, int reg, int slot)
	{
		frame(body);
		body.instruction(0x20, reg);
		body.unpack(-1);
		store(body, slot);
	}

	private static void restoreRegister(WasmWriter body, int reg, int slot)
	{
		load(body, slot);
		body.pack(-1);
		body.instruction(0x21, reg);
	}

	static void build(WasmWriter body, Instruction i)
	{
		address(body, i.iPar1);
		frame(body);
		store(body, PREVIOUS);

		address(body, i.iPar1);
		body.pack(-1);
		body.instruction(0x21, SSADef.R_STCK);

		update(body, i);
		saveRegister(body, SSADef.R_CLSS, CLASS);
		saveRegister(body, SSADef.R_INST, INSTANCE);

		frame(body);
		body.instruction(0x23, 0);
		store(body, STACK);

		frame(body);
		body.pointer(0);
		store(body, EXCEPTION);
	}

	static void update(WasmWriter body, Instruction i)
	{
		address(body, i.iPar1);
		body.integer(i.jDest.iPar3);
		store(body, HANDLER);
	}

	static void reset(WasmWriter body)
	{
		restoreRegister(body, SSADef.R_STCK, PREVIOUS);
	}

	static void raise(WasmWriter body)
	{
		body.instruction(0x23, 0);
		body.memory(body.wide ? 0x29 : 0x28);
		body.instruction(0x24, WasmModule.EXCEPTION);
	}

	static void check(WasmWriter body, boolean handlers, int depth)
	{
		body.instruction(0x23, WasmModule.EXCEPTION);
		body.nonzero();
		body.instruction(0x04, 0x40);

		if (handlers)
		{
			frame(body);
			body.nonzero();
			body.instruction(0x04, 0x40);

			frame(body);
			body.instruction(0x23, WasmModule.EXCEPTION);
			store(body, EXCEPTION);
			body.pointer(0);
			body.instruction(0x24, WasmModule.EXCEPTION);

			restoreRegister(body, SSADef.R_CLSS, CLASS);
			restoreRegister(body, SSADef.R_INST, INSTANCE);
			load(body, STACK);
			body.instruction(0x24, 0);

			// Both enclosing ifs contribute to the branch depth of the dispatch loop.
			load(body, HANDLER);
			body.instruction(0x21, 0);
			body.instruction(0x0C, depth + 2);
			body.write(0x0B);
		}

		body.constant(0);
		body.write(0x0F);
		body.write(0x0B);
	}
}

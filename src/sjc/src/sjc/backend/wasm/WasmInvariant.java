/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSADef;

/**
 * Hoist integer products of immutable parameters out of loops.
 *
 * @author Konloch
 */
final class WasmInvariant
{
	private static class Product
	{
		Instruction load, operation;
		int parameter, index;
		Product next;
	}

	private Product current;
	private int count;
	private final int frameSize;

	WasmInvariant(Instruction first, WasmFrame frame)
	{
		frameSize = frame.count();

		if (frameSize == 0)
			return;

		boolean[] written = new boolean[frameSize];
		Instruction last = first;
		for (Instruction i = first; i != null; i = i.next)
		{
			last = i;

			if (i.type != SSADef.I_ASSIGN && i.type != SSADef.I_INCmem && i.type != SSADef.I_DECmem)
				continue;

			int parameter = frame.parameter(i.reg0);

			if (parameter >= 0)
				written[parameter] = true;
		}

		// Scan backwards to find instructions covered by a back edge.
		int start = last.instrNr;
		for (Instruction i = last; i != null; i = i.prev)
		{
			if (i.type == SSADef.I_JUMP && i.jDest.instrNr < start)
				start = i.jDest.instrNr;

			if (i.instrNr <= start || i.iPar1 != 4 || i.type != SSADef.I_MUL && i.type != SSADef.I_SHL)
				continue;

			Instruction load = operand(i);

			if (load == null)
				continue;

			int parameter = frame.parameter(load.reg1);

			if (parameter < 0 || written[parameter])
				continue;

			Product product = new Product();
			product.load = load;
			product.operation = i;
			product.parameter = parameter;
			product.next = current;
			current = product;
			count++;
		}
	}

	private Instruction operand(Instruction i)
	{
		// Both operands must die immediately. Keep all allocation and release markers intact.
		Instruction right = i.next;

		if (right == null || right.type != SSADef.I_KILLREG || right.reg0 != i.reg2 ||
				right.next == null || right.next.type != SSADef.I_KILLREG || right.next.reg0 != i.reg1)
			return null;

		Instruction constant = i.prev;

		if (constant == null || constant.type != SSADef.I_LOADim_i || constant.iPar1 != 4 || constant.reg0 != i.reg2 ||
				constant.prev == null || constant.prev.type != SSADef.I_ALLOCREG || constant.prev.reg0 != i.reg2)
			return null;

		Instruction address = constant.prev.prev;

		if (address == null || address.type != SSADef.I_KILLREG || address.prev == null)
			return null;

		Instruction load = address.prev;

		if (load.type != SSADef.I_LOADval || load.iPar1 != 4 || load.reg0 != i.reg1 || load.reg1 != address.reg0)
			return null;

		for (Instruction step = i; step != load; step = step.prev)
			if (step.iPar3 != 0 || step.isDest)
				return null;

		return load;
	}

	int groups()
	{
		return count == 0 ? 0 : 1;
	}

	void declare(WasmWriter body)
	{
		if (count == 0)
			return;

		body.unsigned(count);
		body.write(0x7F);
	}

	void initialize(WasmWriter body, int firstLocal)
	{
		int index = firstLocal;
		for (Product product = current; product != null; product = product.next)
		{
			product.index = index++;
			body.instruction(0x20, firstLocal - frameSize + product.parameter);
			body.integer(product.operation.prev.iPar2);
			body.write(product.operation.type == SSADef.I_MUL ? 0x6C : 0x74);
			body.instruction(0x21, product.index);
		}
	}

	boolean lower(WasmWriter body, Instruction i, WasmLocals locals)
	{
		if (current == null)
			return false;

		if (i == current.load || i == current.operation.prev)
			return true;

		if (i != current.operation)
			return false;

		body.instruction(0x20, current.index);
		locals.set(body, i.reg0, 4);
		current = current.next;
		return true;
	}
}

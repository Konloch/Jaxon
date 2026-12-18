/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import sjc.backend.Architecture;
import sjc.backend.Instruction;
import sjc.backend.ssa.SSADef;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WasmFlow
{
	private static class Label
	{
		Instruction start, last, forward;
		Label parent, blocks, next, test;
		int loopDepth, blockDepth;
		boolean guarded;
	}

	private final Label[] labels;
	private Label scope;
	private int depth;

	private WasmFlow(Label[] labels)
	{
		this.labels = labels;
	}

	static WasmFlow create(Instruction first)
	{
		int count = 0;
		for (Instruction i = first; i != null; i = i.next)
			if (i.iPar3 > count)
				count = i.iPar3;

		if (count == 0)
			return null;

		Label[] labels = new Label[count + 1];
		for (int index = 0; index <= count; index++)
			labels[index] = new Label();

		// A backward label encloses every branch that can restart its loop.
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type != SSADef.I_JUMP)
				continue;

			Label target = labels[i.jDest.iPar3];

			if (i.jDest.instrNr <= i.instrNr)
				target.last = i;
			else if (target.forward == null)
				target.forward = i;
		}

		// Open forward blocks in reverse destination order within their enclosing loop.
		Label scope = labels[0];
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.iPar3 == 0)
				continue;

			while (scope.last != null && i.instrNr > scope.last.instrNr)
				scope = scope.parent;

			Label target = labels[i.iPar3];
			target.start = i;
			target.parent = scope;

			if (target.forward != null)
			{
				if (scope.start != null && target.forward.instrNr < scope.start.instrNr)
				{
					// SJC emits a jump to the trailing condition immediately before a pre-tested loop.
					// Other entries into the middle of a loop require the dispatcher.
					Instruction entry = scope.start.prev;
					while (entry != null && (entry.type == Architecture.I_NONE || entry.type == SSADef.I_FLOWHINT))
						entry = entry.prev;

					if (entry != target.forward || entry.iPar1 != SSADef.CC_AL)
						return null;

					scope.test = target;
					scope.guarded = simpleTest(scope);
				}

				target.next = scope.blocks;
				scope.blocks = target;
			}

			if (target.last != null)
			{
				if (scope.last != null && target.last.instrNr > scope.last.instrNr)
					return null;

				scope = target;
			}
		}

		return new WasmFlow(labels);
	}

	private static boolean simpleTest(Label loop)
	{
		if (loop.forward != null || loop.last.iPar1 == SSADef.CC_AL || loop.last.iPar3 != 0)
			return false;

		for (Instruction i = loop.test.forward.next; i != loop.start; i = i.next)
			if (i.iPar3 != 0)
				return false;

		// Duplicate only a short comparison of frame reads and integer constants.
		boolean compared = false;
		int steps = 0, first = 0, defined = 0;
		for (Instruction i = loop.test.start; i != loop.last; i = i.next)
		{
			if (++steps > 24 || i != loop.test.start && i.iPar3 != 0)
				return false;

			if (i.type == Architecture.I_NONE || i.type == SSADef.I_FLOWHINT || i.type == SSADef.I_KILLREG)
				continue;

			if (compared)
				return false;

			if (i.type == SSADef.I_ALLOCREG)
			{
				if (first == 0)
					first = i.reg0;

				continue;
			}

			// Frame forwarding may only remap temporaries allocated inside the test.
			if (first == 0 || i.reg0 < first)
				return false;

			if (i.type != SSADef.I_CMP)
			{
				int bit = 1 << (i.reg0 - first);

				if (i.reg0 - first >= 32 || (defined & bit) != 0)
					return false;

				defined |= bit;
			}

			if (i.type == SSADef.I_CMP)
			{
				if (i.iPar1 != 4 || i.reg1 < first || i.reg0 - first >= 32 || i.reg1 - first >= 32)
					return false;

				compared = (defined & 1 << (i.reg0 - first)) != 0 && (defined & 1 << (i.reg1 - first)) != 0;

				if (!compared)
					return false;
			}
			else if (i.type == SSADef.I_LOADaddr && i.reg1 == SSADef.R_BASE)
				continue;
			else if (i.type == SSADef.I_LOADval && i.iPar1 == 4 && i.prev.type == SSADef.I_LOADaddr && i.prev.reg0 == i.reg1)
				continue;
			else if (i.type != SSADef.I_LOADim_i || i.iPar1 != 4)
				return false;
		}

		return compared;
	}

	private void openBlocks(WasmWriter body)
	{
		for (Label block = scope.blocks; block != null; block = block.next)
		{
			body.instruction(0x02, 0x40);
			block.blockDepth = ++depth;
		}
	}

	void before(WasmWriter body, Instruction i, WASM arch, WasmFrame frame)
	{
		if (scope == null)
		{
			scope = labels[0];
			openBlocks(body);
		}

		while (scope.last != null && i.instrNr > scope.last.instrNr)
		{
			body.write(0x0B);
			depth--;

			if (scope.guarded)
			{
				body.write(0x0B);
				depth--;
			}

			scope = scope.parent;
		}

		if (i.iPar3 == 0)
			return;

		Label target = labels[i.iPar3];

		if (target.forward != null)
		{
			body.write(0x0B);
			depth--;
		}

		if (target.last == null)
			return;

		scope = target;

		// Enter through the same condition as the backedge without testing an entry flag on each iteration.
		if (scope.guarded)
		{
			for (Instruction test = scope.test.start; test != scope.last; test = test.next)
				arch.lowerTest(test, frame);

			body.instruction(0x04, 0x40);
			depth++;
		}

		body.instruction(0x03, 0x40);
		scope.loopDepth = ++depth;
		openBlocks(body);

		// Consume the entry flag before any nested loop can reuse local zero.
		if (scope.test != null && !scope.guarded)
		{
			body.instruction(0x20, 0);
			body.instruction(0x04, 0x40);
			body.integer(0);
			body.instruction(0x21, 0);
			body.instruction(0x0C, depth + 1 - scope.test.blockDepth);
			body.write(0x0B);
		}
	}

	void jump(WasmWriter body, Instruction i)
	{
		Label target = labels[i.jDest.iPar3];

		if (target.forward == i && target.parent.test == target)
		{
			if (target.parent.guarded)
				return;

			body.integer(1);
			body.instruction(0x21, 0);
			return;
		}

		int level = i.jDest.instrNr <= i.instrNr ? target.loopDepth : target.blockDepth;
		body.instruction(i.iPar1 == SSADef.CC_AL ? 0x0C : 0x0D, depth - level);
	}

	void finish(WasmWriter body)
	{
		while (depth > 0)
		{
			body.write(0x0B);
			depth--;
		}
	}
}

/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.x86;

import sjc.backend.Instruction;
import sjc.compbase.Marks;

/**
 * Remove overwritten local stores after frame loads have been forwarded.
 *
 * @author Konloch
 */
class X86DeadStores
{
	static void optimize(Instruction first, X86Registers arch)
	{
		if (arch.mthdContainer.varSize == 0 || (arch.mthdContainer.marker & Marks.K_INTR) != 0)
			return;

		Instruction store = null, address = null;
		int offset = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.isDest || i.jDest != null || i.asmText != null || i.refMthd != null || i.inlineUnitSize != 0)
			{
				store = address = null;
				continue;
			}

			if (i.type == X86Base.I_NONE && i.size == 0)
				continue;

			if (i.type == X86Base.I_LEAregmem && i.reg1 == arch.rBase && (i.reg0 & (X86Registers.REX | 0x0F)) == arch.mPtr &&
					i.reg0 != arch.rBase && i.reg0 != (arch.mPtr | X86Base.R_SP))
			{
				address = i;
				continue;
			}

			// Both stores must cover exactly the same aligned four bytes in the local frame.
			if (i.type == X86Base.I_MOVmemreg && isDword(i.reg1) || i.type == X86Base.I_MOVmemimm && i.iPar3 == 4)
			{
				int slot;

				if (i.reg0 == arch.rBase)
					slot = i.iPar1;
				else if (address != null && i.reg0 == address.reg0 && i.iPar1 == 0)
					slot = address.iPar1;
				else
				{
					store = address = null;
					continue;
				}

				if (slot >= 0 || slot < -arch.mthdContainer.varSize || (slot & 3) != 0)
				{
					store = null;
					continue;
				}

				if (store != null && slot == offset)
					arch.kill(store);

				store = i;
				offset = slot;
				continue;
			}

			// Calls, traps, indirect reads and unrecognized instructions end the proof.
			if (!canSkip(i, arch, offset))
				store = address = null;
			else if (address != null && (i.reg0 | arch.mPtr) == address.reg0)
				address = null;
		}
	}

	private static boolean isDword(int reg)
	{
		return (reg & (X86Registers.REX | 0x0F)) == X86Base.RS_E;
	}

	private static boolean canSkip(Instruction i, X86Registers arch, int offset)
	{
		if (!isDword(i.reg0) || i.reg0 == X86Base.R_EBP || i.reg0 == X86Base.R_ESP)
			return false;

		switch (i.type)
		{
			case X86Base.I_MOVregmem:
				if (i.reg1 != arch.rBase || (i.iPar1 & 3) != 0 || i.iPar1 == offset)
					return false;

				if (i.iPar1 < 0)
					return i.iPar1 >= -arch.mthdContainer.varSize;

				return i.iPar1 >= arch.curVarOffParam && i.iPar1 < arch.curVarOffParam + arch.mthdContainer.parSize;
			case X86Base.I_MOVregreg:
			case X86Base.I_MOVregimm:
			case X86Base.I_ADDregreg:
			case X86Base.I_ADDregimm:
			case X86Base.I_SUBregreg:
			case X86Base.I_SUBregimm:
			case X86Base.I_IMULregreg:
			case X86Registers.I_IMULregimm:
			case X86Base.I_ANDregreg:
			case X86Base.I_ANDregimm:
			case X86Base.I_ORregreg:
			case X86Base.I_ORregimm:
			case X86Base.I_XORregreg:
			case X86Base.I_XORregimm:
			case X86Base.I_SHLregimm:
			case X86Base.I_SHRregimm:
			case X86Base.I_SARregimm:
				return true;
			default:
				return false;
		}
	}
}

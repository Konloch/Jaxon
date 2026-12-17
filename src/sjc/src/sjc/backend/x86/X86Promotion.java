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

/**
 * Replace accesses to a frame slot with its assigned register.
 *
 * @author Konloch
 */
class X86Promotion
{
	static void rewrite(Instruction i, int reg, X86Registers arch)
	{
		int number = (reg >>> 4) & 7;
		boolean wide = (reg & X86Registers.REX) != 0;
		int prefix = (wide ? 8 : 0) | ((reg & AMD64.NRG) != 0 ? 1 : 0);

		switch (i.type)
		{
			case X86Base.I_MOVregmem:
			case X86Base.I_MOVmemreg:
				if (i.type == X86Base.I_MOVregmem)
					i.reg1 = reg;
				else
					i.reg0 = reg;

				i.type = X86Base.I_MOVregreg;
				i.size = 0;
				arch.putFrameMove(i);
				break;
			case X86Base.I_MOVmemimm:
				i.type = wide ? X86Base.I_MOVregimmL : X86Base.I_MOVregimm;
				i.reg0 = reg;
				i.size = 0;

				// Even a zero store must preserve the flags.
				if (prefix != 0)
					i.putByte(0x40 | prefix);

				if (wide)
				{
					// Like the original memory store, C7 sign extends the immediate.
					i.putByte(0xC7);
					i.putByte(0xC0 | number);
					i.putInt(i.iPar2);
					i.lPar = i.iPar2;
					i.iPar2 = 0;
				}
				else
				{
					i.putByte(0xB8 | number);
					i.putInt(i.iPar2);
				}
				break;
			case X86Base.I_INCmem:
			case X86Base.I_DECmem:
				i.type = i.type == X86Base.I_INCmem ? X86Base.I_INCreg : X86Base.I_DECreg;
				i.reg0 = reg;
				i.size = 0;

				if (prefix != 0)
					i.putByte(0x40 | prefix);

				i.putByte(0xFF);
				i.putByte((i.type == X86Base.I_INCreg ? 0xC0 : 0xC8) | number);
				break;
			case X86Base.I_CMPregmem:
				i.type = X86Base.I_CMPregreg;
				i.reg1 = reg;
				i.size = 0;

				if ((i.reg0 & AMD64.NRG) != 0)
					prefix |= 4;

				if (prefix != 0)
					i.putByte(0x40 | prefix);

				i.putByte(0x3B);
				i.putByte(0xC0 | ((i.reg0 >>> 4) & 7) << 3 | number);
				break;
			default:
				return;
		}

		i.iPar1 = i.iPar3 = 0;
	}

	static void load(Instruction before, int reg, int offset, X86Registers arch)
	{
		frameMove(before, reg, offset, arch, true);
	}

	static void store(Instruction before, int reg, int offset, X86Registers arch)
	{
		frameMove(before, reg, offset, arch, false);
	}

	private static void frameMove(Instruction before, int reg, int offset, X86Registers arch, boolean load)
	{
		Instruction i = arch.getUnlinkedInstruction();
		i.prev = before.prev;
		i.next = before;
		i.prev.next = before.prev = i;
		i.type = load ? X86Base.I_MOVregmem : X86Base.I_MOVmemreg;
		i.reg0 = load ? reg : arch.rBase;
		i.reg1 = load ? arch.rBase : reg;
		i.iPar1 = offset;

		int prefix = ((reg & X86Registers.REX) != 0 ? 8 : 0) | ((reg & AMD64.NRG) != 0 ? 4 : 0);

		if (prefix != 0)
			i.putByte(0x40 | prefix);

		i.putByte(load ? 0x8B : 0x89);
		arch.putMem(i, reg & ~(AMD64.NRG | X86Registers.REX), X86Base.R_EBP, offset);
	}
}

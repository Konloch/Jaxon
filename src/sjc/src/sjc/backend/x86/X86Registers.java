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
import sjc.compbase.Ops;
import sjc.compbase.Param;
import sjc.compbase.StdTypes;

/**
 * Frame and register optimizations for IA32 and AMD64.
 *
 * @author Konloch
 */
public abstract class X86Registers extends X86Base
{
	protected final static int REX = 0x200; //extend operand size from 32 to 64 bit
	protected final static int I_IMULregimm = I_IMUL | I_reg0 | I_imm1;

	private final int valueReg, tempReg;
	private final int[] frameOffsets;
	private boolean frameAddressTaken;

	protected X86Registers(int valueReg, int tempReg, int lastReg)
	{
		this.valueReg = valueReg;
		this.tempReg = tempReg;
		frameOffsets = new int[(lastReg >> 4) + 1];
	}

	protected abstract void putMem(Instruction i, int reg0, int reg1, int disp);

	protected abstract void putFrameMove(Instruction i);

	protected boolean genPowerDivision(int dstR, int dst, long divisor, int opPar)
	{
		if (opPar != Ops.A_DIV && opPar != Ops.A_MOD)
			return false;

		boolean negative = divisor < 0;

		if (negative)
			divisor = -divisor;

		if (divisor == 0 || (divisor & (divisor - 1)) != 0)
			return false;

		if (divisor == 1)
		{
			if (opPar == Ops.A_MOD)
				ins(I_XORregreg, dst, dst);
			else if (negative)
				ins(I_NEGreg, dst);

			return true;
		}

		// The unsigned shift also handles the sign bit of the minimum long.
		int shift = 1;
		while ((divisor >>> shift) != 1)
			shift++;

		int type = (dst & REX) == 0 ? StdTypes.T_INT : StdTypes.T_LONG;
		int bits = type == StdTypes.T_INT ? 32 : 64;
		int restore = prepareFreeReg(dstR, 0, 0, type);
		int tmp = allocReg();
		int bias = getReg(1, tmp, type, true);

		// Add divisor - 1 to negative dividends so the shift rounds towards zero.
		ins(I_MOVregreg, bias, dst);

		if (shift != 1)
			ins(I_SARregimm, bias, 0, 0, bits - 1);

		ins(I_SHRregimm, bias, 0, 0, bits - shift);
		ins(I_ADDregreg, dst, bias);

		if (opPar == Ops.A_DIV)
		{
			ins(I_SARregimm, dst, 0, 0, shift);

			if (negative)
				ins(I_NEGreg, dst);
		}
		else
		{
			// AMD64 sign extends a 32-bit immediate. Clear wider masks with shifts.
			if (shift <= 31)
				ins(I_ANDregimm, dst, 0, 0, (int) (divisor - 1));
			else
			{
				ins(I_SHLregimm, dst, 0, 0, bits - shift);
				ins(I_SHRregimm, dst, 0, 0, bits - shift);
			}

			ins(I_SUBregreg, dst, bias);
		}

		deallocRestoreReg(tmp, 0, restore);
		return true;
	}

	public void markFrameAddressTaken()
	{
		// MAGIC.addr can expose a caller's frame to a callee, including from an inline expansion.
		frameAddressTaken = true;
	}

	@Override
	public void finalizeInstructions(Instruction first)
	{
		if ((mthdContainer.marker & Marks.K_NOPT) == 0)
		{
			forwardFrameStores(first);
			keepLoopLocals(first);
			foldFrameUpdates(first);
			reuseFrameLoads(first);
			X86DeadStores.optimize(first, this);

			if (!frameAddressTaken)
				allocateMethodRegisters(first);
		}

		frameAddressTaken = false;
		super.finalizeInstructions(first);
	}

	private Instruction methodBody(Instruction first)
	{
		Instruction push = loopInstruction(first);
		if (push == null || push.type != I_PUSHreg || push.reg0 != rBase)
			return null;

		Instruction frame = push.next;
		if (frame == null || frame.type != I_MOVregreg || frame.reg0 != rBase || frame.reg1 != (mPtr | R_SP))
			return null;

		// Keep the standard frame, including zero initialization and any spilled slots.
		Instruction body = frame.next;
		int bytes = mthdContainer.varSize;

		if (bytes == relocBytes)
			return body != null && body.type == I_PUSHimm ? body.next : null;

		if (bytes == 0)
			return body;

		if (body == null || body.type != I_XORregreg || body.reg0 != R_EBX || body.reg1 != R_EBX)
			return null;

		body = body.next;
		for (int remaining = bytes; remaining > 0; remaining -= relocBytes)
		{
			if (body == null || body.type != I_PUSHreg || body.reg0 != (mPtr | RM_B))
				return null;

			body = body.next;
		}

		return body;
	}

	private int[] spareRegisters(int used)
	{
		int[] registers = new int[relocBytes == 8 ? 9 : 3];
		registers[0] = R_ECX;
		registers[1] = R_EDX;
		registers[2] = R_EBX;

		// R14 and R15 are reserved by the AMD64 backend.
		for (int i = 3; i < registers.length; i++)
			registers[i] = AMD64.R_8D + ((i - 3) << 4);

		for (int i = 0; i < registers.length; i++)
			if ((used & (1 << (registers[i] >> 4))) != 0)
				registers[i] = 0;

		return registers;
	}

	private void allocateMethodRegisters(Instruction first)
	{
		if ((mthdContainer.marker & (Marks.K_INTR | Marks.K_NTCB | Marks.K_EXPORT | Marks.K_PROF | Marks.K_SEPC)) != 0 || ctx.debugCode)
			return;

		int slots = (mthdContainer.varSize + mthdContainer.parSize) >> 2;
		if (slots == 0 || slots > 32)
			return;

		Instruction body = methodBody(first);
		if (body == null)
			return;

		// Reserve every register touched by the existing instruction stream, including subregisters.
		boolean calls = false, frameAddress = false;
		int used = 0, count = 0, accesses = 0;
		for (Instruction i = body; i != null; i = i.next)
		{
			if (i.asmText != null || i.refMthd != null && i.type != I_CALLimm || i.inlineUnitSize != 0 || count >= 4096 ||
					i.instrNr != body.instrNr + count || i.type != I_JUMP && i.jDest != null)
				return;

			count++;
			used |= 1 << ((i.reg0 & ~REX) >> 4) | 1 << ((i.reg1 & ~REX) >> 4) | 1 << ((i.reg2 & ~REX) >> 4);

			switch (i.type)
			{
				case I_NONE:
					if (i.size != 0)
						return;
					break;
				case I_MOVregmem:
				case I_CMPregmem:
					if ((i.reg0 & 15) != RS_E)
						return;
					accesses++;
					break;
				case I_MOVmemreg:
					if ((i.reg1 & 15) != RS_E)
						return;
					accesses++;
					break;
				case I_MOVmemimm:
				case I_INCmem:
				case I_DECmem:
					if (i.iPar3 != 4 && i.iPar3 != relocBytes)
						return;
					accesses++;
					break;
				case I_LEAregmem:
					if (i.reg1 != rBase)
						return;
					frameAddress = true;
					break;
				case I_CALLimm:
					if (i.refMthd == null || i.isDest || i.next == null)
						return;

					// With -c the runtime assignment hook can inspect and replace a stack reference.
					if (ctx.assignCall && i.refMthd == ctx.rteDRAssignMd)
						return;

					// EAX is never allocated. Some results also occupy EDX without an explicit move.
					if (i.refMthd.retRegType == StdTypes.T_DPTR || relocBytes == 4 && i.refMthd.retRegType == StdTypes.T_LONG)
						used |= 1 << (R_EDX >> 4);

					calls = true;
					break;
				case I_SHLregreg:
				case I_SHRregreg:
				case I_SARregreg:
				case I_SHLDregreg:
				case I_SHRDregreg:
					// The shift count lives in CL even when the instruction has no explicit count register.
					used |= 1 << (R_ECX >> 4);
					break;
				case I_JUMP:
					if (i.jDest == null || i.jDest.instrNr < body.instrNr)
						return;
					break;
				case I_POPreg:
					if (i.reg0 == rBase && (i.next == null || i.next.type != I_RETimm))
						return;
					break;
				case I_PUSHreg:
				case I_PUSHimm:
				case I_POPdummy:
				case I_RETimm:
				case I_CMPregreg:
				case I_CMPregimm:
				case I_TESTregreg:
				case I_MOVregreg:
				case I_MOVregimm:
				case I_MOVregimmL:
				case I_MOVSXDregreg:
				case I_LEAarray:
				case I_INCreg:
				case I_DECreg:
				case I_NEGreg:
				case I_NOTreg:
				case I_ADDregreg:
				case I_ADCregreg:
				case I_SBBregreg:
				case I_SBBregimm:
				case I_ADDregimm:
				case I_SUBregreg:
				case I_SUBregimm:
				case I_ANDregreg:
				case I_ANDregimm:
				case I_ORregreg:
				case I_ORregimm:
				case I_XORregreg:
				case I_XORregimm:
				case I_IMULregreg:
				case I_IMULregimm:
				case I_SHLregimm:
				case I_SHRregimm:
				case I_SARregimm:
					break;
				default:
					// Unknown calls, traps, inline assembly and implicit register writes keep the original frame accesses.
					return;
			}

			if ((i.reg0 | mPtr) == rBase && i.type != I_MOVmemreg && i.type != I_MOVmemimm &&
					i.type != I_INCmem && i.type != I_DECmem && i.type != I_POPreg)
				return;
		}

		if (accesses < 3 || relocBytes == 4 && (used & 14) == 14)
			return;

		int[] reads = new int[count], writes = new int[count], branch = new int[count];
		boolean[] fallsThrough = new boolean[count];
		int[] weight = new int[slots], offsets = new int[slots], operand = new int[count];
		int[] liveAtCall = calls ? new int[count] : null;
		int[] loops = new int[count + 1];
		for (Instruction i = body; i != null; i = i.next)
		{
			int index = i.instrNr - body.instrNr;
			branch[index] = -1;
			fallsThrough[index] = i.type != I_RETimm && (i.type != I_JUMP || i.iPar1 != 0);

			if (i.type != I_JUMP)
				continue;

			int target = i.jDest.instrNr - body.instrNr;
			if (target >= count)
				return;

			branch[index] = target;
			if (target <= index)
			{
				loops[target]++;
				loops[index + 1]--;
			}
		}

		// Track a frame address only inside its basic block. Never infer a heap access from an unknown frame alias.
		Instruction address = null;
		int depth = 0, wide = 0, narrow = 0, written = 0;
		for (Instruction i = body; i != null; i = i.next)
		{
			int index = i.instrNr - body.instrNr;
			depth += loops[index];
			int frequency = 1 << (depth > 2 ? 6 : depth * 3);

			if (i.type == I_CALLimm)
			{
				// Exception helpers still need live values preserved, but rarely run on a loop iteration.
				liveAtCall[index] = i.refMthd == ctx.rteDRNullExcMd || i.refMthd == ctx.rteDRBoundExcMd ? 1 : frequency;
				address = null;
				continue;
			}

			if (i.isDest || i.type == I_JUMP)
				address = null;

			if (i.type == I_LEAregmem)
			{
				address = i;
				continue;
			}

			boolean load = i.type == I_MOVregmem || i.type == I_CMPregmem;
			boolean update = i.type == I_INCmem || i.type == I_DECmem;
			if (load || update || i.type == I_MOVmemreg || i.type == I_MOVmemimm)
			{
				int base = load ? i.reg1 : i.reg0;
				int offset = i.iPar1;

				if (base != rBase)
				{
					if (!frameAddress)
						continue;

					if (address == null || address.reg0 != base || offset != 0)
						return;

					offset = address.iPar1;
				}

				int position = offset < 0 ? offset + mthdContainer.varSize : offset - curVarOffParam + mthdContainer.varSize;
				if ((offset & 3) != 0 || position < 0 || position >= slots * 4 || offset >= 0 && offset < curVarOffParam)
					return;

				int slot = position >> 2;
				boolean fullWidth = load ? (i.reg0 & REX) != 0 : i.type == I_MOVmemreg ? (i.reg1 & REX) != 0 : i.iPar3 == 8;

				if (fullWidth)
				{
					if (relocBytes != 8 || (offset & 7) != 0 || slot + 1 >= slots)
						return;

					wide |= 1 << slot;
				}
				else
					narrow |= 1 << slot;

				offsets[slot] = offset;
				operand[index] = slot + 1;

				// A fused compare already consumes its operand without a separate load.
				if (i.type != I_CMPregmem)
					weight[slot] += (update ? 2 : 1) * frequency;

				if (load || update)
					reads[index] = 1 << slot;

				if (!load)
				{
					writes[index] = 1 << slot;
					written |= writes[index];
				}
			}

			if (address != null && (i.reg0 | mPtr) == address.reg0 && i.type != I_MOVmemreg && i.type != I_MOVmemimm &&
					i.type != I_INCmem && i.type != I_DECmem)
				address = null;
		}

		// Split constant stores can overlap either half of an AMD64 long or object reference.
		int overlap = wide & (narrow | narrow >>> 1);
		overlap |= overlap << 1;

		for (int slot = 0; slot < slots; slot++)
			if (weight[slot] < 3 || (overlap & (1 << slot)) != 0)
				weight[slot] = 0;

		int[] entry = new int[1];
		int[] allocation = X86Liveness.allocate(reads, writes, branch, fallsThrough, weight, spareRegisters(used), entry, liveAtCall);

		for (int slot = 0; slot < slots; slot++)
		{
			if (allocation[slot] == 0)
				continue;

			if ((wide & (1 << slot)) != 0)
				allocation[slot] |= REX;

			if ((entry[0] & (1 << slot)) != 0)
				X86Promotion.load(body, allocation[slot], offsets[slot], this);
		}

		Instruction next;
		for (Instruction i = body; i != null; i = next)
		{
			next = i.next;
			int index = i.instrNr - body.instrNr;
			int slot = operand[index] - 1;

			if (slot >= 0 && allocation[slot] != 0)
				X86Promotion.rewrite(i, allocation[slot], this);

			if (i.type == I_CALLimm)
				preserveCall(i, next, liveAtCall[index], written, allocation, offsets);
		}

		enumerateInstructions();
	}

	private void preserveCall(Instruction call, Instruction next, int live, int written, int[] allocation, int[] offsets)
	{
		// Use the original frame so argument offsets, return registers and stack alignment stay intact.
		for (int slot = 0; live != 0; slot++, live >>>= 1)
		{
			if ((live & 1) == 0)
				continue;

			if ((written & (1 << slot)) != 0)
				X86Promotion.store(call, allocation[slot], offsets[slot], this);

			X86Promotion.load(next, allocation[slot], offsets[slot], this);
		}
	}

	private void forwardFrameStores(Instruction first)
	{
		Instruction addr = null;
		int value = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.isDest)
				addr = null;

			if (i.type == I_NONE && i.size == 0)
				continue;

			if (i.type == I_LEAregmem && i.reg1 == rBase && i.reg0 != rBase)
			{
				if (addr != null && addr.reg0 == i.reg0 && addr.iPar1 == i.iPar1)
					kill(i);
				else
				{
					addr = i;
					value = 0;
				}

				continue;
			}

			if (addr == null)
				continue;

			// Only forward consecutive accesses to the same frame slot.
			if (i.type == I_MOVmemreg && i.reg0 == addr.reg0 && i.iPar1 == 0 && (i.reg1 & (REX | 0x0F)) == RS_E)
			{
				value = i.reg1;
				continue;
			}

			if ((i.reg0 | mPtr) == addr.reg0 || (i.reg0 | mPtr) == rBase)
			{
				addr = null;
				continue;
			}

			if (i.type == I_MOVregmem && (i.reg0 & (REX | 0x0F)) == RS_E && ((i.reg1 == addr.reg0 && i.iPar1 == 0) || (i.reg1 == rBase && i.iPar1 == addr.iPar1)))
			{
				if (value != 0)
				{
					i.type = I_MOVregreg;
					i.reg1 = value;
					i.iPar1 = i.size = 0;
					putFrameMove(i);
				}

				value = i.reg0;
				continue;
			}

			value = 0;
			switch (i.type)
			{
				case I_LEAarray:
				case I_ADDregimm:
				case I_SUBregimm:
				case I_ANDregimm:
				case I_ORregimm:
				case I_XORregimm:
				case I_IMULregimm:
				case I_IMULregreg:
				case I_SHLregimm:
				case I_SHRregimm:
				case I_SARregimm:
				case I_ADDregreg:
				case I_SUBregreg:
				case I_ANDregreg:
				case I_ORregreg:
				case I_XORregreg:
					break;
				default:
					addr = null;
			}
		}
	}

	private void keepLoopLocals(Instruction first)
	{
		boolean changed = false;
		for (Instruction i = first; i != null; i = i.next)
			if (i.type == I_JUMP && i.iPar1 == 0 && i.jDest != null && i.jDest.instrNr > i.instrNr && i != first && !i.isDest)
				changed |= keepLoopLocals(first, i);

		if (changed)
			enumerateInstructions();
	}

	private void foldFrameUpdates(Instruction first)
	{
		for (Instruction addr = first; addr != null; addr = addr.next)
		{
			if (addr.type != I_LEAregmem || addr.reg1 != rBase || addr.reg0 == rBase || addr.isDest)
				continue;

			Instruction update = addr.next;
			if (update == null || update.isDest || update.type != I_INCmem && update.type != I_DECmem ||
					update.reg0 != addr.reg0 || update.iPar1 != 0 || update.iPar3 != 4)
				continue;

			// The next load must overwrite the address without using it.
			Instruction load = loopInstruction(update.next);
			if (load == null || (load.reg0 | (rBase & REX)) != addr.reg0 ||
					(load.type != I_MOVregmem || load.reg1 != rBase) && load.type != I_MOVregimm)
				continue;

			update.size = 0;
			update.reg0 = rBase;
			update.iPar1 = addr.iPar1;
			update.putByte(0xFF);
			putMem(update, update.type == I_INCmem ? 0 : 0x10, R_EBP, addr.iPar1);
			kill(addr);
		}
	}

	private int invalidateFrameStore(int valid, int wide, int offset, int size)
	{
		// The write can overlap either half of a cached long or reference.
		int remaining = valid;
		for (int reg = 0; remaining != 0; reg++, remaining >>>= 1)
		{
			if ((remaining & 1) == 0)
				continue;

			int bit = 1 << reg;
			int distance = frameOffsets[reg] - offset;
			if (distance < size && distance > ((wide & bit) != 0 ? -8 : -4))
				valid &= ~bit;
		}

		return valid;
	}

	private boolean keepCounterUpdate(Instruction first, Instruction branch, int slot)
	{
		if (slot >= 0 || (slot & 3) != 0 || branch.jDest == null || branch.jDest.instrNr <= branch.instrNr)
			return false;

		Instruction update = loopInstruction(branch.jDest);

		if (update == null || update.type != I_INCmem && update.type != I_DECmem ||
				update.reg0 != rBase || update.iPar1 != slot || update.iPar3 != 4)
			return false;

		Instruction load = loopInstruction(update.next);

		if (load == null || load.type != I_MOVregmem || load.reg0 != R_EAX || load.reg1 != rBase || load.iPar1 != slot)
			return false;

		// Only the branch carrying the counter in EAX may reach the update.
		Instruction previous = update.prev;
		while (previous != null && previous.type == I_NONE && previous.size == 0 && previous.asmText == null && previous.refMthd == null)
			previous = previous.prev;

		if (previous == null || previous.type != I_JUMP || previous.iPar1 != 0 || previous == branch)
			return false;

		Instruction entry = null;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.jDest == null || i == branch || i.jDest.instrNr <= previous.instrNr || i.jDest.instrNr > load.instrNr)
				continue;

			if (i.jDest.instrNr <= update.instrNr || entry != null || i.type != I_JUMP || i.iPar1 != 0 ||
					i.isDest || i == first || i.instrNr >= branch.instrNr)
				return false;

			entry = i;
		}

		if (entry == null)
			return false;

		// Load once on entry. Keep the frame current for every exit, including exception handlers.
		loopMove(entry, R_EAX, slot, true);
		loopMove(update.next, R_EAX, slot, false);
		kill(load);

		// The single-byte IA32 increment and decrement are REX prefixes in long mode.
		if (relocBytes == 8)
			X86Promotion.rewrite(update, R_EAX, this);
		else
		{
			update.size = update.iPar1 = update.iPar3 = 0;
			update.type = update.type == I_INCmem ? I_INCreg : I_DECreg;
			update.reg0 = R_EAX;
			update.putByte(update.type == I_INCreg ? 0x40 : 0x48);
		}

		return true;
	}

	private void reuseFrameLoads(Instruction first)
	{
		boolean interrupt = (mthdContainer.marker & Marks.K_INTR) != 0;
		boolean changed = false;
		int valid = 0, wide = 0, zeroExtend = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.isDest)
				valid = 0;

			if (i.type == I_NONE && i.size == 0)
				continue;

			// Keep registers holding unrelated locals across direct frame writes.
			if (i.type == I_MOVmemimm || i.type == I_INCmem || i.type == I_DECmem)
			{
				if (i.reg0 == rBase && !interrupt && (i.iPar3 == 1 || i.iPar3 == 2 || i.iPar3 == 4 || i.iPar3 == 8))
					valid = invalidateFrameStore(valid, wide, i.iPar1, i.iPar3);
				else
					valid = 0;

				continue;
			}

			if (i.type == I_MOVmemreg)
			{
				if (i.reg0 != rBase || (i.reg1 & 0x0F) != RS_E)
				{
					valid = 0;
					continue;
				}

				boolean large = (i.reg1 & REX) != 0;
				valid = interrupt ? 0 : invalidateFrameStore(valid, wide, i.iPar1, large ? 8 : 4);

				int src = (i.reg1 & ~REX) >> 4;
				int bit = 1 << src;
				frameOffsets[src] = i.iPar1;
				valid |= bit;
				wide = large ? wide | bit : wide & ~bit;

				// On AMD64 a 32-bit reload clears the upper half, but the store did not.
				zeroExtend = (mPtr & REX) != 0 && !large ? zeroExtend | bit : zeroExtend & ~bit;
				continue;
			}

			// Other stores, calls and implicit general register writes end the range.
			switch (i.type)
			{
				case I_JUMP:
					if (!interrupt && !frameAddressTaken && (valid & ~wide & ~zeroExtend & 1) != 0)
						changed |= keepCounterUpdate(first, i, frameOffsets[0]);

					valid = 0;
					continue;
				case I_CMPregreg:
				case I_CMPregimm:
				case I_CMPregmem:
				case I_CMPmemreg:
				case I_CMPmemimm:
				case I_FLDmem:
				case I_FILDmem:
				case I_FCHS:
				case I_FADDP:
				case I_FSUBP:
				case I_FMULP:
				case I_FDIVP:
				case I_FDUP:
				case I_FXCH:
				case I_FFREE:
				case I_FINCSTP:
				case I_FCOMIP:
					continue;
				case I_MOVregmem:
				case I_MOVregreg:
				case I_MOVregimm:
				case I_MOVregimmL:
				case I_MOVSXregreg:
				case I_MOVSXregmem:
				case I_MOVZXregreg:
				case I_MOVZXregmem:
				case I_MOVSXDregreg:
				case I_MOVSXDregmem:
				case I_MOVarray:
				case I_MOVindexed:
				case I_LEAregmem:
				case I_LEAarray:
				case I_ADDregreg:
				case I_ADDregimm:
				case I_ADDregmem:
				case I_SUBregreg:
				case I_SUBregimm:
				case I_SUBregmem:
				case I_IMULregreg:
				case I_IMULregimm:
				case I_INCreg:
				case I_DECreg:
				case I_NEGreg:
				case I_NOTreg:
				case I_ANDregreg:
				case I_ANDregimm:
				case I_ANDregmem:
				case I_ORregreg:
				case I_ORregimm:
				case I_ORregmem:
				case I_XORregreg:
				case I_XORregimm:
				case I_XORregmem:
				case I_SHLregreg:
				case I_SHRregreg:
				case I_SARregreg:
				case I_SHLregimm:
				case I_SHRregimm:
				case I_SARregimm:
					break;
				default:
					valid = 0;
					continue;
			}

			if ((i.reg0 & 0x0F) != RS_E || (i.reg0 | mPtr) == rBase)
			{
				valid = 0;
				continue;
			}

			int dst = (i.reg0 & ~REX) >> 4;
			int bit = 1 << dst;
			boolean large = (i.reg0 & REX) != 0;
			int matches = valid & (large ? wide : ~wide);
			boolean extend = (zeroExtend & bit) != 0;
			zeroExtend &= ~bit;

			if (i.type == I_MOVregreg)
			{
				int src = (i.reg1 & ~REX) >> 4;

				if ((matches & (1 << src)) != 0)
				{
					frameOffsets[dst] = frameOffsets[src];
					valid |= bit;
					wide = large ? wide | bit : wide & ~bit;
				}
				else
					valid &= ~bit;

				continue;
			}

			if (i.type != I_MOVregmem || i.reg1 != rBase)
			{
				valid &= ~bit;
				continue;
			}

			int offset = i.iPar1;
			if ((matches & bit) != 0 && frameOffsets[dst] == offset && !extend)
			{
				kill(i);
				continue;
			}

			for (int src = 0; matches != 0; src++, matches >>>= 1)
			{
				if ((matches & 1) == 0 || frameOffsets[src] != offset)
					continue;

				i.type = I_MOVregreg;
				i.reg1 = (src << 4) | RS_E | (large ? REX : 0);
				i.iPar1 = i.size = 0;
				putFrameMove(i);
				break;
			}

			frameOffsets[dst] = offset;
			valid |= bit;
			wide = large ? wide | bit : wide & ~bit;
		}

		if (changed)
			enumerateInstructions();
	}

	private Instruction loopInstruction(Instruction i)
	{
		while (i != null && i.type == I_NONE && i.size == 0 && i.asmText == null && i.refMthd == null)
			i = i.next;

		return i;
	}

	private boolean isLoopParameter(int slot)
	{
		if ((mthdContainer.marker & Marks.K_INTR) != 0)
			return false;

		for (Param par = mthdContainer.param; par != null; par = par.nextParam)
			if (par.relOff + curVarOffParam == slot)
				return par.type.baseType == StdTypes.T_INT && par.type.arrDim == 0;

		return false;
	}

	private boolean keepLoopLocals(Instruction first, Instruction entry)
	{
		// The condition reloads the counter and limit into EAX and valueReg on every path.
		Instruction count = loopInstruction(entry.jDest);

		if (count == null || count.type != I_MOVregmem || count.reg0 != R_EAX || count.reg1 != rBase)
			return false;

		Instruction limit = loopInstruction(count.next);

		if (limit == null || limit.type != I_MOVregmem || limit.reg0 != valueReg || limit.reg1 != rBase)
			return false;

		Instruction compare = loopInstruction(limit.next);

		if (compare == null || compare.type != I_CMPregreg || compare.reg0 != R_EAX || compare.reg1 != valueReg)
			return false;

		Instruction jump = loopInstruction(compare.next);

		if (jump == null || jump.type != I_JUMP || jump.iPar1 == 0 || jump.next == null || jump.jDest == null ||
				jump.jDest.instrNr <= entry.instrNr || jump.jDest.instrNr >= entry.jDest.instrNr)
			return false;

		Instruction address = loopInstruction(entry.next);

		if (address == null || address != loopInstruction(jump.jDest) || address.type != I_LEAregmem || address.reg0 != (mPtr | R_AX) || address.reg1 != rBase)
			return false;

		int slot = address.iPar1;
		int counter = count.iPar1;
		int bound = limit.iPar1;

		if (slot >= 0 && !isLoopParameter(slot))
			return false;

		if (counter >= 0 || ((slot | counter | bound) & 3) != 0 || slot == counter || slot == bound || counter == bound)
			return false;

		Instruction load = loopInstruction(address.next);

		if (load == null || load.type != I_MOVregmem || load.reg0 != valueReg || load.reg1 != address.reg0 || load.iPar1 != 0)
			return false;

		// An indexed read may precede the arithmetic if it uses the same counter.
		Instruction step = loopInstruction(load.next);
		Instruction index = null;
		if (step != null && step.type == I_MOVregmem)
		{
			int pointer = tempReg | (rBase & REX);
			if (step.reg0 != pointer || step.reg1 != rBase || step.iPar1 == slot || step.iPar1 == counter)
				return false;

			index = loopInstruction(step.next);
			if (index == null || index.type != I_MOVregmem || index.reg0 != (tempReg == R_ECX ? R_EDX : R_ECX) ||
					index.reg1 != rBase || index.iPar1 != counter)
				return false;

			Instruction element = loopInstruction(index.next);
			if (element == null || element.type != I_MOVarray || element.reg0 != tempReg || (element.reg1 & ~REX) != index.reg0 ||
					(pointer != tempReg && element.reg2 != pointer))
				return false;

			step = loopInstruction(element.next);
		}

		Instruction last = null;
		while (step != null && step.type != I_LEAregmem)
		{
			switch (step.type)
			{
				case I_MOVmemreg:
					if (step.reg0 != address.reg0 || step.reg1 != valueReg || step.iPar1 != 0)
						return false;
					break;
				case I_LEAarray:
					if (step.reg0 != step.reg1 || (rBase & REX) != 0 && step.reg2 != step.reg0)
						return false;
					// A scaled self-add uses the same register checks as arithmetic.
				case I_MOVregreg:
				case I_ADDregreg:
				case I_SUBregreg:
				case I_ANDregreg:
				case I_ORregreg:
				case I_XORregreg:
				case I_IMULregreg:
					if (step.reg1 != valueReg && step.reg1 != tempReg)
						return false;
					// Check the destination for both register and immediate operations.
				case I_ADDregimm:
				case I_SUBregimm:
				case I_ANDregimm:
				case I_ORregimm:
				case I_XORregimm:
				case I_IMULregimm:
				case I_SHLregimm:
				case I_SHRregimm:
				case I_SARregimm:
					if (step.reg0 != valueReg && step.reg0 != tempReg)
						return false;
					break;
				default:
					return false;
			}

			last = step;
			step = loopInstruction(step.next);
		}

		if (last == null || last.type != I_MOVmemreg || step == null || step.reg0 != address.reg0 || step.reg1 != rBase || step.iPar1 != counter)
			return false;

		Instruction update = loopInstruction(step.next);

		if (update == null || (update.type != I_INCmem && update.type != I_DECmem) || update.reg0 != address.reg0 ||
				update.iPar1 != 0 || update.iPar3 != 4 || loopInstruction(update.next) != count || entry.jDest.instrNr <= update.instrNr)
			return false;

		for (Instruction i = first; i != null; i = i.next)
			if (i != entry && i != jump && i.jDest != null && i.jDest.instrNr > entry.instrNr && i.jDest.instrNr <= jump.instrNr)
				return false;

		// EAX holds the counter, valueReg the running value. Restore the original exit registers.
		loopMove(entry, R_EAX, counter, true);
		loopMove(entry, valueReg, slot, true);
		loopMove(jump.next, valueReg, bound, true);
		loopMove(jump.next, valueReg, slot, false);
		loopMove(jump.next, R_EAX, counter, false);

		kill(address);
		kill(load);

		if (index != null)
		{
			index.type = I_MOVregreg;
			index.reg1 = R_EAX;
			index.iPar1 = index.size = 0;
			putFrameMove(index);
		}

		for (Instruction i = load.next; i != step; i = i.next)
			if (i.type == I_MOVmemreg || i.type == I_MOVregreg && i.reg0 == valueReg && i.reg1 == valueReg)
				kill(i);

		kill(step);
		kill(count);
		kill(limit);

		update.size = 0;
		update.type = update.type == I_INCmem ? I_INCreg : I_DECreg;
		update.reg0 = R_EAX;
		update.putByte(0xFF);
		update.putByte(update.type == I_INCreg ? 0xC0 : 0xC8);

		compare.size = 0;
		compare.type = I_CMPregmem;
		compare.reg1 = rBase;
		compare.iPar1 = bound;
		compare.putByte(0x3B);
		putMem(compare, R_EAX, R_EBP, bound);
		return true;
	}

	private void loopMove(Instruction before, int reg, int offset, boolean load)
	{
		Instruction i = getUnlinkedInstruction();
		i.prev = before.prev;
		i.next = before;
		i.prev.next = before.prev = i;
		i.type = load ? I_MOVregmem : I_MOVmemreg;
		i.reg0 = load ? reg : rBase;
		i.reg1 = load ? rBase : reg;
		i.iPar1 = offset;
		i.putByte(load ? 0x8B : 0x89);
		putMem(i, reg, R_EBP, offset);
	}
}

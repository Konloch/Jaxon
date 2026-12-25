/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.x86;

import sjc.backend.Instruction;
import sjc.backend.VectorLoop;
import sjc.compbase.AccVar;
import sjc.compbase.Marks;
import sjc.compbase.Ops;
import sjc.compbase.Param;
import sjc.compbase.StdTypes;
import sjc.output.PE32;

/**
 * Frame and register optimizations for IA32 and AMD64.
 *
 * @author Konloch
 * @date 12/17/2026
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

	@Override
	public boolean supportsPrimitiveCopy()
	{
		// IA32 MOVS uses ES for the destination. Custom kernels can use a separate data segment.
		return !(this instanceof IA32Opti) && !ctx.embedded && !ctx.dynaMem &&
				(relocBytes == 8 || ctx.desktopStack || ctx.imgOut instanceof PE32);
	}

	@Override
	public void genPrimitiveCopy(VectorLoop loop, AccVar srcPos, AccVar destPos)
	{
		int size = loop.elementSize;
		int shift = size == 8 ? 3 : size == 4 ? 2 : size == 2 ? 1 : 0;
		int bytes = mPtr | R_DX, distance = mPtr | R_AX;
		int restore = storeReg(RegA | RegC | RegD);
		Instruction fallback = getUnlinkedInstruction();
		Instruction done = getUnlinkedInstruction();
		nextJumpsUnsigned = false;

		ins(I_MOVregmem, R_ECX, rBase, curVarOffParam + loop.bound.relOff);
		ins(I_CMPregimm, R_ECX, 0, 0, 4);
		insJump(done, Ops.C_LW);

		ins(I_PUSHreg, rInst);
		ins(I_PUSHreg, rClss);
		genCopyAddress(rInst, loop.source, srcPos, shift, fallback);
		genCopyAddress(rClss, loop.destination, destPos, shift, fallback);

		ins(I_MOVregreg, R_EDX, R_ECX);

		if (shift != 0)
			ins(I_SHLregimm, bytes, 0, 0, shift);

		// Preserve the scalar loop's cascading writes when the destination starts inside the source.
		ins(I_MOVregreg, distance, rClss);
		ins(I_SUBregreg, distance, rInst);
		ins(I_CMPregreg, distance, bytes);
		insJump(fallback, Ops.C_BO);

		// Match the scalar access width. IA32 copies each long or double as two dwords.
		if (size == 8 && relocBytes == 4)
			ins(I_SHLregimm, R_ECX, 0, 0, 1);

		Instruction copy = getUnlinkedInstruction();
		appendInstruction(copy);
		copy.type = I_MAGC;
		copy.putByte(0xFC); //cld
		copy.putByte(0xF3); //rep

		if (size == 2)
			copy.putByte(0x66);
		else if (size == 8 && relocBytes == 8)
			copy.putByte(0x48);

		copy.putByte(size == 1 ? 0xA4 : 0xA5); //movs
		ins(I_MOVregmem, R_EAX, rBase, curVarOffParam + loop.bound.relOff);
		ins(I_MOVmemreg, rBase, R_EAX, loop.counter.relOff);

		appendInstruction(fallback);
		ins(I_POPreg, rClss);
		ins(I_POPreg, rInst);
		appendInstruction(done);
		restoreReg(restore);
	}

	private void genCopyAddress(int array, AccVar param, AccVar position, int shift, Instruction fallback)
	{
		ins(I_MOVregmem, array, rBase, curVarOffParam + param.relOff);
		ins(I_ORregreg, array, array);
		insJump(fallback, Ops.C_EQ);

		// Unsigned checks reject negative counts and positions without adding them.
		ins(I_MOVregmem, R_EDX, array, ctx.rteSArrayLength);
		ins(I_SUBregreg, R_EDX, R_ECX);
		insJump(fallback, Ops.C_BO);
		ins(I_MOVregmem, R_EAX, rBase, curVarOffParam + position.relOff);
		ins(I_CMPregreg, R_EAX, R_EDX);
		insJump(fallback, SC_AB);

		int offset = mPtr | R_AX;

		if (shift != 0)
			ins(I_SHLregimm, offset, 0, 0, shift);

		ins(I_ADDregreg, array, offset);
		ins(I_ADDregimm, array, 0, 0, ctx.rteSArray.instScalarTableSize);
	}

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
	public int insertFlowHint(int hint, int id)
	{
		if (hint == F_LOOPSTART && relocBytes == 8 && usedRegs == 0 && curInlineLevel == 0)
		{
			// Only a loop entered with no live temporaries can borrow registers from its caller.
			Instruction entry = lastInstruction();

			if (entry != null && entry.type == I_JUMP && entry.iPar1 == 0)
				entry.lPar = F_LOOPSTART;
		}

		return 0;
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
		if (slots == 0)
			return;

		Instruction body = methodBody(first);
		if (body == null)
			return;

		if (relocBytes == 8 && !ctx.embedded && !ctx.dynaMem && !ctx.assignCall)
		{
			boolean regional = slots > 32;
			for (Instruction i = body; i != null; i = i.next)
			{
				if (i.type == I_PUSHip || i.asmText != null || i.inlineUnitSize != 0 || i.type != I_JUMP && i.jDest != null)
					return;

				if (i.type == I_MOVarray || i.type == I_MAGC)
					regional = true;
			}

			if (regional)
			{
				allocateLoopRegisters(first, body);
				return;
			}
		}

		if (slots <= 32)
			allocateRegisters(body, null, slots);
	}

	private void allocateLoopRegisters(Instruction first, Instruction body)
	{
		// Enter through the initial jump to the condition and leave by falling through the back edge.
		for (Instruction entry = body; entry != null; entry = entry.next)
		{
			if (entry.type != I_JUMP || entry.lPar != F_LOOPSTART || entry.iPar1 != 0 || entry.isDest ||
					entry.jDest == null || entry.jDest.instrNr <= entry.instrNr)
				continue;

			Instruction jump = entry.jDest;
			while (jump != null && jump.instrNr - entry.instrNr < 512)
			{
				// A null check in the loop condition branches over the exception call before the back edge.
				if (jump.type == I_JUMP)
				{
					Instruction call = loopInstruction(jump.next);

					if (jump.iPar1 != Ops.C_NE || call == null || call.type != I_CALLimm || call.refMthd != ctx.rteDRNullExcMd ||
							jump.jDest == null || !isUntilNextRealIns(call.next, jump.jDest))
						break;
				}

				jump = jump.next;
			}

			if (jump == null || jump.type != I_JUMP || jump.next == null || jump.iPar1 == 0 || jump.jDest == null ||
					jump.jDest.instrNr <= entry.instrNr || jump.jDest.instrNr >= entry.jDest.instrNr ||
					loopInstruction(jump.jDest) != loopInstruction(entry.next))
				continue;

			boolean closed = true;
			for (Instruction i = first; i != null; i = i.next)
			{
				if (i.jDest == null)
					continue;

				boolean inside = i.instrNr >= entry.instrNr && i.instrNr <= jump.instrNr;
				boolean target = i.jDest.instrNr >= entry.instrNr && i.jDest.instrNr <= jump.instrNr;

				if (inside != target || i.jDest == entry)
				{
					closed = false;
					break;
				}
			}

			if (closed && allocateRegisters(entry, jump.next, 32))
				entry = jump;
		}
	}

	private boolean allocateRegisters(Instruction body, Instruction end, int slots)
	{
		// Reserve every register touched by the existing instruction stream, including subregisters.
		boolean calls = false, frameAddress = false;
		int used = 0, count = 0, accesses = 0;
		for (Instruction i = body; i != end; i = i.next)
		{
			if (i.asmText != null || i.refMthd != null && i.type != I_CALLimm || i.inlineUnitSize != 0 || count >= 4096 ||
					i.instrNr != body.instrNr + count || i.type != I_JUMP && i.jDest != null)
				return false;

			count++;
			used |= 1 << ((i.reg0 & ~REX) >> 4) | 1 << ((i.reg1 & ~REX) >> 4) | 1 << ((i.reg2 & ~REX) >> 4);

			switch (i.type)
			{
				case I_NONE:
					if (i.size != 0)
						return false;
					break;
				case I_MOVregmem:
				case I_CMPregmem:
					if ((i.reg0 & 15) != RS_E)
						return false;
					accesses++;
					break;
				case I_MOVmemreg:
					if ((i.reg1 & 15) != RS_E)
						return false;
					accesses++;
					break;
				case I_MOVmemimm:
				case I_INCmem:
				case I_DECmem:
					if (i.iPar3 != 4 && i.iPar3 != relocBytes)
						return false;
					accesses++;
					break;
				case I_LEAregmem:
					if (end != null || i.reg1 != rBase)
						return false;
					frameAddress = true;
					break;
				case I_MOVarray:
					if (end == null || i.reg1 == rBase || i.reg2 == rBase)
						return false;
					break;
				case I_LEAarray:
					if (end != null && (i.reg1 == rBase || i.reg2 == rBase))
						return false;
					break;
				case I_CALLimm:
					if (end != null && i.refMthd != ctx.rteDRNullExcMd && i.refMthd != ctx.rteDRBoundExcMd)
						return false;

					if (i.refMthd == null || i.isDest || i.next == null)
						return false;

					// With -c the runtime assignment hook can inspect and replace a stack reference.
					if (ctx.assignCall && i.refMthd == ctx.rteDRAssignMd)
						return false;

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
						return false;
					break;
				case I_RETimm:
					if (end != null)
						return false;
					break;
				case I_POPreg:
					if (i.reg0 == rBase && (i.next == null || i.next.type != I_RETimm))
						return false;
					break;
				case I_PUSHreg:
				case I_PUSHimm:
				case I_POPdummy:
				case I_CMPregreg:
				case I_CMPregimm:
				case I_TESTregreg:
				case I_MOVregreg:
				case I_MOVregimm:
				case I_MOVregimmL:
				case I_MOVSXDregreg:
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
					return false;
			}

			if ((i.reg0 | mPtr) == rBase && i.type != I_MOVmemreg && i.type != I_MOVmemimm &&
					i.type != I_INCmem && i.type != I_DECmem && i.type != I_POPreg)
				return false;
		}

		// Model the frame writeback as an extra instruction.
		if (end != null)
			count++;

		if (accesses < 3 || relocBytes == 4 && (used & 14) == 14)
			return false;

		int[] reads = new int[count], writes = new int[count], branch = new int[count];
		boolean[] fallsThrough = new boolean[count];
		int[] weight = new int[slots], offsets = new int[slots], operand = new int[count];
		int[] liveAtCall = calls ? new int[count] : null;
		int[] loops = new int[count + 1];
		for (Instruction i = body; i != end; i = i.next)
		{
			int index = i.instrNr - body.instrNr;
			branch[index] = -1;
			fallsThrough[index] = i.type != I_RETimm && (i.type != I_JUMP || i.iPar1 != 0);

			if (i.type != I_JUMP)
				continue;

			int target = i.jDest.instrNr - body.instrNr;
			if (target >= count)
				return false;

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
		for (Instruction i = body; i != end; i = i.next)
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
						return false;

					offset = address.iPar1;
				}

				int position = offset < 0 ? offset + mthdContainer.varSize : offset - curVarOffParam + mthdContainer.varSize;
				int slot = position >> 2;

				if (end != null)
				{
					// Only map aligned local slots used by this loop, regardless of the total frame size.
					if ((offset & 7) != 0 || offset < -mthdContainer.varSize)
						return false;

					if (offset >= 0)
						continue;

					slot = 0;
					while (slot < slots && offsets[slot] != 0 && offsets[slot] != offset)
						slot++;

					if (slot == slots)
						return false;
				}
				else if ((offset & 3) != 0 || position < 0 || position >= slots * 4 || offset >= 0 && offset < curVarOffParam)
					return false;

				boolean fullWidth = load ? (i.reg0 & REX) != 0 : i.type == I_MOVmemreg ? (i.reg1 & REX) != 0 : i.iPar3 == 8;

				if (fullWidth)
				{
					if (relocBytes != 8 || (offset & 7) != 0 || end == null && slot + 1 >= slots)
						return false;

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

		if (end == null)
			overlap |= overlap << 1;
		else
		{
			// A zero-trip loop must also restore the original value of every written slot.
			overlap = wide & narrow;
			reads[count - 1] = written;
			branch[count - 1] = -1;
		}

		for (int slot = 0; slot < slots; slot++)
			if (weight[slot] < 3 || (overlap & (1 << slot)) != 0)
				weight[slot] = 0;

		int[] entry = new int[1];
		int[] registers = spareRegisters(end == null ? used : used | 14);
		int[] allocation = X86Liveness.allocate(reads, writes, branch, fallsThrough, weight, registers, entry, liveAtCall);

		boolean allocated = false;
		for (int slot = 0; slot < slots; slot++)
		{
			if (allocation[slot] == 0)
				continue;

			allocated = true;

			if ((wide & (1 << slot)) != 0)
				allocation[slot] |= REX;

			if ((entry[0] & (1 << slot)) != 0)
				X86Promotion.load(body, allocation[slot], offsets[slot], this);
		}

		if (!allocated)
			return false;

		// A closed loop starts with no live temporaries. Reserve RCX for a read-only slot only when CL is also unused.
		if (end != null && (used & (1 << (R_ECX >> 4))) == 0)
		{
			int available = wide & ~(written | narrow);
			int best = -1;
			for (int slot = 0; slot < slots; slot++)
			{
				if ((available & (1 << slot)) == 0 || allocation[slot] != 0 || weight[slot] < 3)
					continue;

				if (best < 0 || weight[slot] > weight[best])
					best = slot;
			}

			if (best >= 0)
			{
				allocation[best] = REX | R_ECX;
				X86Promotion.load(body, allocation[best], offsets[best], this);

				// The original frame remains authoritative even if an exception helper returns.
				if (liveAtCall != null)
					for (Instruction i = body; i != end; i = i.next)
						if (i.type == I_CALLimm)
							liveAtCall[i.instrNr - body.instrNr] |= 1 << best;
			}
		}

		Instruction next;
		for (Instruction i = body; i != end; i = next)
		{
			next = i.next;
			int index = i.instrNr - body.instrNr;
			int slot = operand[index] - 1;

			if (slot >= 0 && allocation[slot] != 0)
				X86Promotion.rewrite(i, allocation[slot], this);

			if (i.type == I_CALLimm)
				preserveCall(i, next, liveAtCall[index], written, allocation, offsets);
		}

		if (end != null)
			for (int slot = 0; slot < slots; slot++)
				if (allocation[slot] != 0 && (written & (1 << slot)) != 0)
					X86Promotion.store(end, allocation[slot], offsets[slot], this);

		enumerateInstructions();

		if (relocBytes == 8 && !ctx.globalSourceLineHints && (mthdContainer.marker & Marks.K_SLHI) == 0)
		{
			foldConditionalUpdates(body, end);

			if (end != null)
			{
				reuseLoopRegisters(body, end);
				moveExceptionCalls(body, end);
				enumerateInstructions();
				threadLoopBranches(body, end);
				enumerateInstructions();
			}
		}

		return true;
	}

	private void reuseLoopRegisters(Instruction body, Instruction end)
	{
		int cleared = 0;
		for (Instruction i = body; i != end; i = i.next)
		{
			if (i.isDest)
				cleared = 0;

			if (i.type == I_NONE)
				continue;

			if (intMove(i))
			{
				int bit = 1 << (i.reg0 >> 4);

				if (i.reg0 == i.reg1 && (cleared & bit) != 0)
					kill(i);

				cleared |= bit;
				continue;
			}

			// A 32-bit load already cleared the upper half of the destination.
			cleared = i.type == I_MOVarray && (i.reg0 & mPtr) == RS_E ? 1 << (i.reg0 >> 4) : 0;

			if (i.type != I_CMPregreg || i.isDest)
				continue;

			Instruction jump = i.next;
			while (jump != null && jump.type == I_NONE && !jump.isDest)
				jump = jump.next;

			if (jump == null || jump.type != I_JUMP || jump.isDest || jump.iPar1 == 0 || jump.jDest.instrNr >= i.instrNr)
				continue;

			// Only bypass copies on the back edge. Other entries still need the loads.
			Instruction first = loopInstruction(jump.jDest);

			if (!intMove(first) || first.reg0 != i.reg0 || first.reg1 == i.reg1 || !sameValue(i, first.reg0, first.reg1))
				continue;

			Instruction second = loopInstruction(first.next);

			if (!intMove(second) || second.reg0 != i.reg1 || second.reg1 == i.reg0 || !sameValue(i, second.reg0, second.reg1))
				continue;

			jump.jDest = second.next;
			jump.jDest.isDest = true;
		}
	}

	private void moveExceptionCalls(Instruction entry, Instruction end)
	{
		// The initial jump skips the cold blocks. Keep all pushes, spills and reloads in their original order.
		Instruction after = entry;
		for (Instruction jump = entry.next; jump != end; jump = jump.next)
		{
			if (jump.type != I_JUMP || jump.iPar1 != Ops.C_NE && jump.iPar1 != Ops.C_BO || jump.jDest.instrNr <= jump.instrNr)
				continue;

			Instruction call = null;
			Instruction i;
			for (i = jump.next; i != jump.jDest && !i.isDest; i = i.next)
			{
				if (i.type == I_CALLimm && call == null)
					call = i;
				else if (i.type != I_NONE && i.type != I_PUSHreg && i.type != I_MOVregmem && i.type != I_MOVmemreg)
					break;
			}

			if (i != jump.jDest || call == null || call.refMthd != (jump.iPar1 == Ops.C_NE ? ctx.rteDRNullExcMd : ctx.rteDRBoundExcMd))
				continue;

			Instruction first = jump.next;
			Instruction last = i.prev;
			jump.next = i;
			i.prev = jump;
			jump.iPar1 = jump.iPar1 == Ops.C_NE ? Ops.C_EQ : SC_AE;
			jump.jDest = first;
			first.isDest = true;

			// Resume at the original success label if the runtime helper returns.
			Instruction resume = getUnlinkedInstruction();
			resume.type = I_JUMP;
			resume.size = fullIPChangeBytes + 1;
			resume.jDest = i;
			resume.prev = last;
			last.next = resume;
			resume.next = after.next;
			resume.next.prev = resume;
			after.next = first;
			first.prev = after;
			after = resume;
		}
	}

	private void threadLoopBranches(Instruction body, Instruction end)
	{
		for (Instruction jump = body.next; jump != end; jump = jump.next)
		{
			if (jump.type != I_JUMP || jump.iPar1 != 0 || jump.isDest || jump.lPar == F_LOOPSTART ||
					jump.jDest.instrNr <= jump.instrNr || isUntilNextRealIns(jump.next, jump.jDest))
				continue;

			Instruction first = loopInstruction(jump.jDest);

			if (!intMove(first))
				continue;

			Instruction second = loopInstruction(first.next);

			if (!intMove(second))
				continue;

			Instruction compare = loopInstruction(second.next);

			if (compare == null || compare.type != I_CMPregreg || compare.reg0 != first.reg0 || compare.reg1 != second.reg0)
				continue;

			Instruction branch = loopInstruction(compare.next);

			if (branch == null || branch.type != I_JUMP || branch.iPar1 == 0 || branch.jDest.instrNr >= jump.instrNr ||
					branch.next == null || branch.instrNr >= end.instrNr)
				continue;

			// Both successors can use the comparison registers. Reproduce their values and flags on both edges.
			copyBefore(jump, first);
			copyBefore(jump, second);
			copyBefore(jump, compare);
			copyBefore(jump, branch);
			jump.jDest = branch.next;
			jump.jDest.isDest = true;
		}
	}

	private void copyBefore(Instruction before, Instruction source)
	{
		Instruction i = getUnlinkedInstruction();
		i.prev = before.prev;
		i.next = before;
		i.prev.next = before.prev = i;
		i.type = source.type;
		i.reg0 = source.reg0;
		i.reg1 = source.reg1;
		i.iPar1 = source.iPar1;
		i.jDest = source.jDest;
		i.token = source.token;

		for (int offset = 0; offset < source.size; offset++)
			i.putByte(source.code[offset]);
	}

	private boolean intMove(Instruction i)
	{
		return i != null && i.type == I_MOVregreg && (i.reg0 & mPtr) == RS_E && (i.reg1 & mPtr) == RS_E;
	}

	private boolean sameValue(Instruction compare, int reg, int other)
	{
		// Trace both copies back to a common source. The first copy must also clear the upper half.
		boolean written = false;
		for (Instruction i = compare.prev; i != null && !i.isDest; i = i.prev)
		{
			if (i.type == I_NONE && i.size == 0)
				continue;

			if (!intMove(i))
				break;

			if (i.reg0 == reg)
			{
				reg = i.reg1;
				written = true;
			}

			if (i.reg0 == other)
				other = i.reg1;

			if (written && reg == other)
				return true;
		}

		return false;
	}

	private Instruction registerUpdate(Instruction load)
	{
		if (!intMove(load) || load.reg0 != R_EAX)
			return null;

		Instruction op = loopInstruction(load.next);

		if (op == null || op.reg0 != R_EAX || op.type != I_ADDregimm && op.type != I_SUBregimm)
			return null;

		Instruction store = loopInstruction(op.next);

		if (!intMove(store) || store.reg1 != R_EAX || store.reg0 == R_EAX || store.reg0 == R_EDX)
			return null;

		Instruction jump = loopInstruction(store.next);
		return jump != null && jump.type == I_JUMP && jump.iPar1 == 0 ? jump : null;
	}

	private void foldConditionalUpdates(Instruction body, Instruction end)
	{
		for (Instruction compare = body; compare != end; compare = compare.next)
		{
			if (compare.type != I_CMPregreg || compare.reg0 != R_EAX || compare.reg1 != R_EDX || compare.isDest)
				continue;

			Instruction branch = loopInstruction(compare.next);

			if (branch == null || branch.type != I_JUMP || branch.iPar1 != Ops.C_GE && branch.iPar1 != Ops.C_LE)
				continue;

			Instruction left = loopInstruction(branch.next);
			Instruction jump = registerUpdate(left);

			if (jump == null || !isUntilNextRealIns(jump.next, branch.jDest))
				continue;

			Instruction a = loopInstruction(branch.jDest);

			if (!intMove(a) || a.reg0 != R_EAX || !sameValue(compare, R_EAX, a.reg1))
				continue;

			Instruction b = loopInstruction(a.next);

			if (!intMove(b) || b.reg0 != R_EDX || b.reg1 == R_EAX || !sameValue(compare, R_EDX, b.reg1))
				continue;

			Instruction other = loopInstruction(b.next);

			if (other == null || other.type != I_CMPregreg || other.reg0 != R_EAX || other.reg1 != R_EDX)
				continue;

			Instruction equal = loopInstruction(other.next);

			if (equal == null || equal.type != I_JUMP || equal.iPar1 != (branch.iPar1 == Ops.C_GE ? Ops.C_LE : Ops.C_GE))
				continue;

			Instruction right = loopInstruction(equal.next);
			Instruction tail = registerUpdate(right);

			if (tail == null || loopInstruction(tail.jDest) != loopInstruction(jump.jDest) || end != null && tail.instrNr >= end.instrNr)
				continue;

			// Both temporaries and the arithmetic flags must be dead at the join.
			Instruction first = loopInstruction(jump.jDest);

			if (!intMove(first) || first.reg0 != R_EAX || first.reg1 == R_EAX || first.reg1 == R_EDX)
				continue;

			Instruction second = loopInstruction(first.next);

			if (!intMove(second) || second.reg0 != R_EDX || second.reg1 == R_EDX)
				continue;

			Instruction test = loopInstruction(second.next);

			if (test == null || test.type != I_CMPregreg)
				continue;

			Instruction i;
			for (i = compare.next; i != tail.next; i = i.next)
				if (i.isDest && i != branch.jDest || i.asmText != null || i.refMthd != null)
					break;

			if (i != tail.next)
				continue;

			for (i = body; i != end; i = i.next)
				if (i != branch && i.jDest == branch.jDest)
					break;

			if (i != end)
				continue;

			Instruction leftOp = loopInstruction(left.next);
			Instruction rightOp = loopInstruction(right.next);
			int leftReg = loopInstruction(leftOp.next).reg0;
			int rightReg = loopInstruction(rightOp.next).reg0;

			// Keep the two branches together and let both use the original comparison.
			updateAddress(leftOp, left.reg1, leftReg);
			updateAddress(rightOp, right.reg1, rightReg);
			branch.iPar1 = branch.iPar1 == Ops.C_GE ? Ops.C_GT : Ops.C_LW;
			kill(left);
			left.type = I_JUMP;
			left.iPar1 = Ops.C_EQ;
			left.jDest = equal.jDest;
			left.size = branch.size;

			for (i = leftOp.next; i != jump; i = i.next)
				kill(i);

			for (i = jump.next; i != rightOp; i = i.next)
				kill(i);

			for (i = rightOp.next; i != tail; i = i.next)
				kill(i);
		}
	}

	private void updateAddress(Instruction op, int src, int dest)
	{
		int offset = op.type == I_ADDregimm ? op.iPar2 : -op.iPar2;
		int prefix = ((src & AMD64.NRG) != 0 ? 1 : 0) | ((dest & AMD64.NRG) != 0 ? 4 : 0);
		kill(op);
		op.type = I_LEAregmem;
		op.reg0 = dest;
		op.reg1 = src | REX;
		op.iPar1 = offset;

		if (prefix != 0)
			op.putByte(0x40 | prefix);

		op.putByte(0x8D);
		putMem(op, dest & ~AMD64.NRG, src & ~AMD64.NRG, offset);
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

/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.riscv;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSADef;
import sjc.compbase.Marks;
import sjc.compbase.Mthd;
import sjc.compbase.StdTypes;

/**
 * SSA lowering for RV32IM and RV64IM. Java results use a0/a1,
 * class and instance use s2/s3. Each argument word occupies 16 stack bytes.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class RISCV extends Callbacks
{
	private static final int NULL_INTERFACE_ARG = -2;
	private int[] registers = new int[64];
	private int locals, spills, executionBias;
	private Mthd method;

	public RISCV(int size)
	{
		super(size);

		needsAlignedVrbls = true;
		maxInstrCodeSize = 512;
	}

	public void setExecutionBias(int bias)
	{
		// ESP32-C3 SRAM has distinct instruction and data bus aliases.
		executionBias = bias;
	}

	@Override
	public void fatalError(String message)
	{
		if (method != null)
			message = method.owner.name + "." + method.name + ": " + message;

		super.fatalError(message);
	}

	@Override
	public void putRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		if (wide)
			mem.putLong(loc, offset, mem.getAddrAsInt(ptr, ptrOff) & 0xFFFFFFFFL);
		else
			super.putRef(loc, offset, ptr, ptrOff);
	}

	@Override
	public void putCodeRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		// AUIPC/JALR uses the same displacement on both SRAM aliases.
		int distance = mem.getAddrAsInt(ptr, ptrOff) - mem.getAddrAsInt(loc, offset);
		if ((distance & 3) != 0)
			fatalError("Unaligned RISC-V call target");
		mem.putInt(loc, offset, 0x17 | FUNCTION << 7 | (distance + 2048 & 0xFFFFF000));
		mem.putInt(loc, offset + 4, 0x67 | RETURN << 7 | FUNCTION << 15 | distance << 20);
	}

	@Override
	public void genPushConstVal(int val, int type)
	{
		if (type != StdTypes.T_DPTR || val != 0)
		{
			super.genPushConstVal(val, type);
			return;
		}

		Instruction i = getUnlinkedInstruction();
		i.type = NULL_INTERFACE_ARG;
		appendInstruction(i);
	}

	private int physical(int reg)
	{
		switch (reg)
		{
			case SSADef.R_PRIR:
				return PRIMARY;
			case SSADef.R_CLSS:
				return UNIT;
			case SSADef.R_INST:
				return INSTANCE;
			case SSADef.R_BASE:
				return FRAME;
			case SSADef.R_STCK:
				return STACK;
		}

		return 0;
	}

	private boolean pair(int type)
	{
		return type == -2 || type == 8 && !wide;
	}

	@Override
	void load(Instruction i, int dst, int src, int type)
	{
		int reg = physical(src);

		if (reg == 0)
		{
			read(i, dst, FRAME, registers[src] - locals, pair(type) ? -2 : -1);
			return;
		}

		move(i, dst, reg);

		if (pair(type))
			move(i, dst + 1, reg + 1);
	}

	@Override
	void store(Instruction i, int dst, int src, int type)
	{
		int reg = physical(dst);

		if (reg == 0)
		{
			write(i, src, FRAME, registers[dst] - locals, pair(type) ? -2 : -1);
			return;
		}

		move(i, reg, src);

		if (pair(type))
			move(i, reg + 1, src + 1);
	}

	private void enter(Instruction i)
	{
		method = i.refMthd;

		if ((method.marker & Marks.K_INTR) != 0)
			fatalError("RISC-V interrupt methods are unsupported");

		if ((method.marker & Marks.K_NTCB) != 0)
			enterCallback(i, method);

		locals = i.iPar1;
		address(i, STACK, STACK, -16);
		write(i, FRAME, STACK, 0, -1);
		write(i, RETURN, STACK, relocBytes, -1);
		move(i, FRAME, STACK);
		address(i, STACK, STACK, -((locals + spills + 15) & -16));

		if (locals != 0)
		{
			address(i, LEFT, FRAME, -locals);
			write(i, 0, LEFT, 0, -1);
			address(i, LEFT, LEFT, relocBytes);
			emit(i, branch(1, LEFT, FRAME, -8));
		}
	}

	private void leave(Instruction i)
	{
		move(i, STACK, FRAME);
		read(i, FRAME, STACK, 0, -1);
		read(i, RETURN, STACK, relocBytes, -1);
		address(i, STACK, STACK, 16 + stackBytes(i.iPar2));

		if (i.type == SSADef.I_LEAVEINL)
		{
			method = i.refMthd;
			locals = method.varSize;
		}
		else
		{
			if ((method.marker & Marks.K_NTCB) != 0)
				leaveCallback(i, method);

			imm(i, 0x67, 0, RETURN, 0);
		}
	}

	@Override
	public void finalizeInstructions(Instruction first)
	{
		if (regCnt > registers.length)
			registers = new int[regCnt * 2];

		// Each live virtual register needs at most two machine words.
		spills = 0;
		int depth = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_ALLOCREG)
			{
				depth += 2 * relocBytes;
				registers[i.reg0] = -depth;

				if (depth > spills)
					spills = depth;
			}
			else if (i.type == SSADef.I_KILLREG)
				depth -= 2 * relocBytes;
		}

		if (depth != 0)
			fatalError("RISC-V unbalanced SSA registers");

		int offset = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			i.iPar3 = offset;
			lower(i);
			offset += i.size;
		}

		patch(first);
	}

	private void immediate(Instruction i, int dst, int type)
	{
		if (i.type == SSADef.I_LOADim_l || i.type == SSADef.I_PUSHim_l)
		{
			constant(i, dst, i.lPar);

			if (!wide)
				constant(i, dst + 1, (int) (i.lPar >>> 32));
		}
		else if (i.type == SSADef.I_LOADnp || i.type == SSADef.I_PUSHnp)
		{
			move(i, dst, 0);

			if (type == -2)
				move(i, dst + 1, 0);
		}
		else if (i.type == SSADef.I_LOADim_p)
			constant(i, dst, i.iPar1 & 0xFFFFFFFFL);
		else
			constant(i, dst, i.iPar2);
	}

	private void push(Instruction i, int type)
	{
		if (i.type == SSADef.I_PUSH)
			load(i, LEFT, i.reg0, type);
		else
		{
			if (i.type == SSADef.I_PUSHim_l)
				type = 8;

			immediate(i, LEFT, type);
		}

		address(i, STACK, STACK, pair(type) ? -32 : -16);
		write(i, LEFT, STACK, 0, pair(type) ? -2 : -1);
	}

	private void conversion(Instruction i, int type)
	{
		load(i, LEFT, i.reg1, i.iPar2);

		if (wide && type == -1 && i.iPar2 == 4)
		{
			imm(i, 0x1013, LEFT, LEFT, 32);
			imm(i, 0x5013, LEFT, LEFT, 32);
		}
		else if (!wide && type == 8 && i.iPar2 != 8)
		{
			if (i.iPar2 == -1)
				move(i, LEFT + 1, 0);
			else
				imm(i, 0x5013, LEFT + 1, LEFT, 0x41F);
		}
		else
			convert(i, LEFT, type);

		store(i, i.reg0, LEFT, type);
	}

	private void call(Instruction i, int off)
	{
		if (i.type == SSADef.I_CALLind)
		{
			load(i, LEFT, i.reg0, -2);
			read(i, RIGHT, LEFT + 1, off, 4);
			op(i, 0x33, RIGHT, UNIT, RIGHT);
			read(i, FUNCTION, RIGHT, 0, -1);
		}
		else
		{
			load(i, LEFT, i.reg0, -1);
			read(i, FUNCTION, LEFT, off, -1);
		}

		address(i, FUNCTION, FUNCTION, ctx.codeStart + executionBias);
		imm(i, 0x67, RETURN, FUNCTION, 0);
	}

	private void lower(Instruction i)
	{
		int type = i.iPar1;

		if (i.type == SSADef.I_CONV && (floating(type) || floating(i.iPar2)))
		{
			floatConvert(i);
			return;
		}

		if (i.type > 0 && (i.type & SSADef.IP_size) != 0 && floating(type))
		{
			if (floatingOp(i))
				return;

			// Loads, stores and copies move the raw bits.
			type--;
		}

		switch (i.type)
		{
			case I_NONE:
			case SSADef.I_MARKER:
			case SSADef.I_NFREG:
			case SSADef.I_REGRANGE:
			case SSADef.I_KILLREG:
			case SSADef.I_KILLOJMP:
			case SSADef.I_FLOWHINT:
			case SSADef.I_SAVE:
			case SSADef.I_REST:
			case SSADef.I_TFUPD1:
			case SSADef.I_ALLOCREG:
				break;

			case I_MAGC:
				if (i.inlineUnitSize != 4 || (i.size & 3) != 0)
					fatalError("RISC-V assembly requires MAGIC.inline32 instruction words");
				break;

			case SSADef.I_ENTER:
			case SSADef.I_ENTERINL:
				enter(i);
				break;
			case SSADef.I_LEAVE:
			case SSADef.I_LEAVEINL:
				leave(i);
				break;

			case SSADef.I_LOADnp:
			case SSADef.I_LOADim_i:
			case SSADef.I_LOADim_p:
			case SSADef.I_LOADim_l:
				if (i.type == SSADef.I_LOADim_p)
					type = -1;

				immediate(i, RESULT, type);
				store(i, i.reg0, RESULT, type);
				break;

			case SSADef.I_LOADaddr:
				load(i, LEFT, i.reg1, -1);
				address(i, RESULT, LEFT, i.reg1 == SSADef.R_BASE && type >= 0 ? 16 + stackBytes(type) : type);
				store(i, i.reg0, RESULT, -1);
				break;
			case SSADef.I_LOADval:
			case SSADef.I_LOADcmplx:
				load(i, LEFT, i.reg1, -1);
				read(i, RESULT, LEFT, i.iPar2, type);
				store(i, i.reg0, RESULT, type);
				break;
			case SSADef.I_ASSIGN:
			case SSADef.I_ASSIGNcmplx:
				load(i, LEFT, i.reg0, -1);
				load(i, RIGHT, i.reg1, type);
				write(i, RIGHT, LEFT, i.iPar2, type);
				break;
			case SSADef.I_COPY:
				load(i, LEFT, i.reg1, type);
				store(i, i.reg0, LEFT, type);
				break;
			case SSADef.I_CONV:
				conversion(i, type);
				break;

			case SSADef.I_ADD:
			case SSADef.I_SUB:
			case SSADef.I_AND:
			case SSADef.I_OR:
			case SSADef.I_XOR:
			case SSADef.I_MUL:
			case SSADef.I_DIV:
			case SSADef.I_MOD:
			case SSADef.I_SHL:
			case SSADef.I_SHRL:
			case SSADef.I_SHRA:
			case SSADef.I_NEG:
			case SSADef.I_NOT:
			case SSADef.I_BINV:
			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				arithmetic(i);
				break;

			case SSADef.I_CMP:
				compare(i);
				break;
			case SSADef.I_TFBUILD:
			case SSADef.I_TFUPD2:
			case SSADef.I_TFRESET:
				throwFrame(i);
				break;
			case SSADef.I_EXCEPT:
				emit(i, 0x00100073); //ebreak
				break;
			case SSADef.I_JUMP:
				jump(i);
				break;

			case NATIVE_STACK:
				address(i, STACK, STACK, -i.iPar2);
				break;
			case NATIVE_PARAMETER:
				load(i, LEFT, i.reg0, type);
				write(i, LEFT, STACK, i.iPar2, type);
				break;
			case CALL_CALLBACK:
			case CALL_INT_CALLBACK:
				callback(i);
				break;

			case NULL_INTERFACE_ARG:
				address(i, STACK, STACK, -32);
				write(i, 0, STACK, 0, -2);
				break;
			case SSADef.I_PUSH:
			case SSADef.I_PUSHnp:
			case SSADef.I_PUSHim_i:
			case SSADef.I_PUSHim_l:
				push(i, type);
				break;
			case SSADef.I_POP:
				read(i, LEFT, STACK, 0, pair(type) ? -2 : -1);
				address(i, STACK, STACK, pair(type) ? 32 : 16);
				store(i, i.reg0, LEFT, type);
				break;

			case SSADef.I_CALLim_p:
				emit(i, 0);
				emit(i, 0);
				addToCodeRefFixupList(i, 0);
				break;
			case SSADef.I_MOVEMAP:
				if (i.reg0 == SSADef.R_PRIR)
					move(i, PRIMARY + 1, PRIMARY);
				else
					write(i, PRIMARY, FRAME, registers[i.reg0] - locals + relocBytes, -1);
				break;
			case SSADef.I_CALLind:
			case SSADef.I_CALL:
				call(i, type);
				break;

			case SSADef.I_BOUND:
				load(i, LEFT, i.reg0, -1);
				load(i, RIGHT, i.reg1, 4);
				read(i, LEFT, LEFT, type, 4);
				op(i, 0x3033, TEMP, RIGHT, LEFT);
				op(i, 0x40000033, COMPARE, 0, TEMP);
				break;
			case SSADef.I_DEREF:
				load(i, LEFT, i.reg1, -1);
				load(i, RIGHT, i.reg2, 4);
				constant(i, RESULT, i.iPar2);
				op(i, 0x02000033, RESULT, RESULT, RIGHT);
				op(i, 0x33, RESULT, RESULT, LEFT);
				address(i, RESULT, RESULT, type);
				store(i, i.reg0, RESULT, -1);
				break;

			default:
				fatalError("Unsupported RISC-V SSA instruction " + (i.type & SSADef.ICODEMASK));
		}
	}
}

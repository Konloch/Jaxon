/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.mips;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSA;
import sjc.backend.ssa.SSADef;
import sjc.compbase.Marks;
import sjc.compbase.Mthd;
import sjc.compbase.Ops;
import sjc.compbase.Param;
import sjc.compbase.StdTypes;
import sjc.output.MIPSObject;

/**
 * MIPS integer lowering for Allegrex, VR4300, R3000 and R5900.
 * Java values use 32-bit words. The SDK entry stub keeps the image base in s7.
 *
 * @author Konloch
 * @date 12/18/2026
 */
public class MIPS extends SSA
{
	private static final int IMAGE_ADDRESS = -2, NULL_INTERFACE_ARG = -3;
	private static final int SAVE_CONTEXT = -4, RESTORE_CONTEXT = -5, NATIVE_CALL = -6;
	private static final int NATIVE_STACK = -7, NATIVE_PARAMETER = -8, SAVED_STACK = 18;
	private static final int PRIMARY = 2, LEFT = 8, RIGHT = 10, RESULT = 12, TEMP = 14;
	private static final int UNIT = 16, INSTANCE = 17, BASE = 23, COMPARE = 24, FUNCTION = 25;
	private static final int STACK = 29, FRAME = 30, RETURN = 31;
	private static final int ADDU = 0x21, SUBU = 0x23, AND = 0x24, OR = 0x25, XOR = 0x26, NOR = 0x27;
	private static final int SLT = 0x2A, SLTU = 0x2B, SLLV = 4, SRLV = 6, SRAV = 7;
	private static final int INVERT_FLOAT = 0x100;
	private final boolean n64, r3000, r5900;
	private final int alignment;
	private int[] registers = new int[64];
	private int locals, spills;
	private int stored, source;
	private Instruction delayed;
	private int pending;
	private Mthd method;

	public MIPS(String arch)
	{
		super(4);

		n64 = arch.equals("vr4300");
		r3000 = arch.equals("r3000");
		r5900 = arch.equals("r5900");
		alignment = r5900 ? 16 : 8;
		bigEndian = n64;
		needsAlignedVrbls = true;
		maxInstrCodeSize = 256;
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
		super.putRef(loc, offset, ptr, ptrOff);

		if (loc != null)
			((MIPSObject) ctx.imgOut).reference(mem.getAddrAsInt(loc, offset), ptr != null);
	}

	@Override
	public void putCodeRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		int distance = mem.getAddrAsInt(ptr, ptrOff) - mem.getBaseAddress();
		mem.putInt(loc, offset, 0x3C000000 | FUNCTION << 16 | distance >>> 16);
		mem.putInt(loc, offset + 4, 0x34000000 | FUNCTION << 21 | FUNCTION << 16 | (distance & 65535));
	}

	private Instruction instruction(int type)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = type;
		appendInstruction(i);
		return i;
	}

	@Override
	public void genPushConstVal(int val, int type)
	{
		if (type == StdTypes.T_DPTR && val == 0)
			instruction(NULL_INTERFACE_ARG);
		else
			super.genPushConstVal(val, type);
	}

	@Override
	public void genSaveInstContext()
	{
		instruction(SAVE_CONTEXT);
	}

	@Override
	public void genRestInstContext()
	{
		instruction(RESTORE_CONTEXT);
	}

	@Override
	public void genLoadVarAddr(int dst, int src, Object loc, int off)
	{
		if (src != 0 || loc == null)
		{
			super.genLoadVarAddr(dst, src, loc, off);
			return;
		}

		Instruction i = instruction(IMAGE_ADDRESS);
		i.reg0 = dst;
		i.iPar2 = mem.getAddrAsInt(loc, off) - mem.getBaseAddress();
	}

	@Override
	public void genLoadConstUnitContext(int dst, Object loc)
	{
		genLoadVarAddr(dst, 0, loc, 0);
	}

	public void genLinkCall(Mthd target)
	{
		Instruction i = instruction(NATIVE_CALL);
		i.iPar1 = target.retType.baseType;
		i.iPar2 = target.parSize;
		i.refMthd = target;
	}

	private int order(int word)
	{
		if (n64)
			return word << 24 | word << 8 & 0x00FF0000 | word >>> 8 & 0xFF00 | word >>> 24;

		return word;
	}

	private void emit(Instruction i, int word)
	{
		stored = 0;
		delayed = null;
		i.putInt(order(word));
	}

	private void op(Instruction i, int code, int dst, int left, int right)
	{
		emit(i, left << 21 | right << 16 | dst << 11 | code);
	}

	private void imm(Instruction i, int code, int dst, int base, int value)
	{
		emit(i, code << 26 | base << 21 | dst << 16 | (value & 65535));
	}

	private void move(Instruction i, int dst, int src)
	{
		if (dst != src)
			op(i, ADDU, dst, src, 0);
	}

	private void constant(Instruction i, int dst, int value)
	{
		if (value >= -32768 && value <= 32767)
		{
			imm(i, 9, dst, 0, value);
			return;
		}

		imm(i, 15, dst, 0, value >>> 16);

		if ((value & 65535) != 0)
			imm(i, 13, dst, dst, value);
	}

	private void address(Instruction i, int dst, int base, int off)
	{
		if (off >= -32768 && off <= 32767)
		{
			if (off != 0 || dst != base)
				imm(i, 9, dst, base, off);

			return;
		}

		constant(i, TEMP, off);
		op(i, ADDU, dst, base, TEMP);
	}

	private void memory(Instruction i, int code, int reg, int base, int off)
	{
		if (off < -32768 || off > 32767)
			fatalError("MIPS displacement exceeds 16 bits");

		boolean loading = code >= 32 && code <= 37;

		// An independent second load can fill the R3000 load delay slot.
		if (delayed == i && loading && base != pending && reg != pending)
			i.size -= 4;

		imm(i, code, reg, base, off);

		if (r3000 && loading)
		{
			emit(i, 0);
			delayed = i;
			pending = reg;
		}
	}

	private void read(Instruction i, int dst, int base, int off, int type)
	{
		if (type == 8 || type == -2)
		{
			int low = n64 && type == 8 ? 4 : 0;
			memory(i, 35, dst + 1, base, off + 4 - low);
			memory(i, 35, dst, base, off + low);
			return;
		}

		memory(i, type == 1 ? 32 : type == 2 ? 33 : type == 3 ? 37 : 35, dst, base, off);
	}

	private void write(Instruction i, int src, int base, int off, int type)
	{
		if (type == 8 || type == -2)
		{
			int low = n64 && type == 8 ? 4 : 0;
			memory(i, 43, src, base, off + low);
			memory(i, 43, src + 1, base, off + 4 - low);
			return;
		}

		memory(i, type == 1 ? 40 : type == 2 || type == 3 ? 41 : 43, src, base, off);
	}

	private void convert(Instruction i, int dst, int type)
	{
		if (type == 1 || type == 2)
		{
			int shift = type == 1 ? 24 : 16;
			op(i, shift << 6, dst, 0, dst);
			op(i, shift << 6 | 3, dst, 0, dst);
		}
		else if (type == 3)
			imm(i, 12, dst, dst, 65535);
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

		return assigned(reg, 0);
	}

	private int assigned(int reg, int fallback)
	{
		return r3000 && reg >= SSADef.R_GPRS && registers[reg] > 0 ? registers[reg] : fallback;
	}

	// Keep a single word in a0-a3 only when its entire lifetime is in one
	// straight-line block. Calls, native words and helper routines own those registers.
	private boolean temporary(Instruction allocation)
	{
		if (allocation.iPar1 == -2 || allocation.iPar1 >= 5)
			return false;

		for (Instruction i = allocation.next; i != null; i = i.next)
		{
			if (i.type == SSADef.I_KILLREG && i.reg0 == allocation.reg0)
				return true;

			if (i.isDest || i.jDest != null || i.type < 0 || i.type == SSADef.I_CALL || i.type == SSADef.I_CALLind ||
					i.type == SSADef.I_CALLim_p || i.type == SSADef.I_MOVEMAP || i.type == SSADef.I_CONV && i.iPar2 == 5)
				return false;

			if ((i.type & SSADef.IP_size) != 0 && (i.iPar1 == -2 || i.iPar1 >= 5))
				return false;
		}

		return false;
	}

	private int operand(Instruction i, int dst, int src, int type)
	{
		int reg = assigned(src, 0);

		if (reg != 0)
			return reg;

		load(i, dst, src, type);
		return dst;
	}

	private void load(Instruction i, int dst, int src, int type)
	{
		// The last single-word spill is still in its source register on fallthrough.
		if (stored != 0 && stored == src && type != 8 && type != -2)
		{
			move(i, dst, source);
			return;
		}

		int reg = physical(src);

		if (reg == 0)
		{
			memory(i, 35, dst, FRAME, registers[src] - locals);

			if (type == 8 || type == -2)
				memory(i, 35, dst + 1, FRAME, registers[src] - locals + 4);

			return;
		}

		move(i, dst, reg);

		if (type == 8 || type == -2)
			move(i, dst + 1, reg + 1);
	}

	private void store(Instruction i, int dst, int src, int type)
	{
		int reg = physical(dst);

		if (reg == 0)
		{
			memory(i, 43, src, FRAME, registers[dst] - locals);

			if (type == 8 || type == -2)
				memory(i, 43, src + 1, FRAME, registers[dst] - locals + 4);
			else if (r3000)
			{
				stored = dst;
				source = src;
			}

			return;
		}

		move(i, reg, src);

		if (type == 8 || type == -2)
			move(i, reg + 1, src + 1);
	}

	// Interrupt handlers can save registers on the current stack. Keep Java
	// argument slots eight bytes wide on the VR4300 and sixteen on the R5900.
	private int stackBytes(int bytes)
	{
		return r5900 ? bytes * 4 : n64 ? bytes * 2 : bytes;
	}

	private void enter(Instruction i)
	{
		method = i.refMthd;

		if ((method.marker & (Marks.K_INTR | Marks.K_NTCB)) != 0)
			fatalError("MIPS interrupt and callback methods are unsupported");

		locals = i.iPar1;
		address(i, STACK, STACK, -alignment);
		write(i, FRAME, STACK, 0, 4);
		write(i, RETURN, STACK, 4, 4);
		move(i, FRAME, STACK);
		address(i, STACK, STACK, -((locals + spills + alignment - 1) & -alignment));

		if (locals != 0)
		{
			address(i, LEFT, FRAME, -locals);
			write(i, 0, LEFT, 0, 4);
			address(i, LEFT, LEFT, 4);
			imm(i, 5, FRAME, LEFT, -3);
			emit(i, 0);
		}
	}

	private void leave(Instruction i)
	{
		move(i, STACK, FRAME);
		read(i, FRAME, STACK, 0, 4);
		read(i, RETURN, STACK, 4, 4);
		address(i, STACK, STACK, alignment + stackBytes(i.iPar2));

		if (i.type == SSADef.I_LEAVEINL)
		{
			method = i.refMthd;
			locals = method.varSize;
		}
		else
		{
			op(i, 8, 0, RETURN, 0);
			emit(i, 0);
		}
	}

	@Override
	public void finalizeInstructions(Instruction first)
	{
		if (regCnt > registers.length)
			registers = new int[regCnt * 2];

		// A slot can hold a long or an interface pair. Reuse it when the
		// corresponding virtual register is released, even across calls.
		spills = 0;
		int depth = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.jDest != null)
				i.jDest.isDest = true;

			if (i.type == SSADef.I_ALLOCREG)
			{
				depth += 8;
				registers[i.reg0] = -depth;

				if (depth > spills)
					spills = depth;
			}
			else if (i.type == SSADef.I_KILLREG)
				depth -= 8;
		}

		if (depth != 0)
			fatalError("MIPS unbalanced SSA registers");

		stored = 0;
		delayed = null;
		int offset = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.isDest || i.type == I_MAGC || i.reg0 == stored && (i.type == SSADef.I_KILLREG || i.type == SSADef.I_ALLOCREG))
				stored = 0;

			if (r3000 && i.type == SSADef.I_ALLOCREG && registers[i.reg0] >= -32 && temporary(i))
				registers[i.reg0] = 3 - registers[i.reg0] / 8;

			i.iPar3 = offset;
			lower(i);
			offset += i.size;
		}

		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type != SSADef.I_JUMP)
				continue;

			int distance = i.jDest.iPar3 - i.iPar3 - 4;
			if (distance < -131072 || distance >= 131072 || (distance & 3) != 0)
				fatalError("MIPS branch out of range");
			i.replaceInt(0, order(branch(i.iPar1) | (distance >> 2 & 65535)));
		}
	}

	private int branch(int condition)
	{
		switch (condition)
		{
			case SSADef.CC_AL:
				return 0x10000000;
			case SSADef.CC_LW:
			case SSADef.CC_BO:
				return 0x04000000 | COMPARE << 21;
			case SSADef.CC_GE:
				return 0x04010000 | COMPARE << 21;
			case SSADef.CC_LE:
				return 0x18000000 | COMPARE << 21;
			case SSADef.CC_GT:
				return 0x1C000000 | COMPARE << 21;
			case SSADef.CC_EQ:
				return 0x10000000 | COMPARE << 21;
			case SSADef.CC_NE:
				return 0x14000000 | COMPARE << 21;
		}

		fatalError("Unsupported MIPS branch");
		return 0;
	}

	@Override
	public int comparisonCondition(int type, int condition, boolean jumpOnTrue)
	{
		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
			return jumpOnTrue ? condition : condition | INVERT_FLOAT;

		return super.comparisonCondition(type, condition, jumpOnTrue);
	}

	@Override
	public int genComp(int left, int right, int type, int condition)
	{
		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
		{
			super.genComp(left, right, type, condition & ~INVERT_FLOAT);
			return (condition & INVERT_FLOAT) != 0 ? condition ^ INVERT_FLOAT ^ Ops.INVCBIT : condition;
		}

		return super.genComp(left, right, type, condition);
	}

	// Convert IEEE sign-magnitude bits to signed keys. Both zeros become zero.
	private void floatingKey(Instruction i, int reg, boolean wide)
	{
		int high = wide ? reg + 1 : reg;
		op(i, 31 << 6 | 3, TEMP, 0, high);
		op(i, 1 << 6, high, 0, high);
		op(i, 1 << 6 | 2, high, 0, high);

		if (wide)
		{
			op(i, SLTU, 6, 0, reg);
			op(i, OR, RESULT, high, 6);
			op(i, XOR, reg, reg, TEMP);
			op(i, SUBU, reg, reg, TEMP);
			op(i, AND, 6, 6, TEMP);
		}
		else
			move(i, RESULT, high);

		op(i, SLTU, RESULT, 4, RESULT);
		op(i, OR, 5, 5, RESULT);
		op(i, XOR, high, high, TEMP);
		op(i, SUBU, high, high, TEMP);

		if (wide)
			op(i, SUBU, high, high, 6);
	}

	private void compare(Instruction i)
	{
		// Produce -1, 0 or 1 without subtracting operands that can overflow.
		int type = i.iPar1;
		boolean floating = type == 5 || type == 9;
		if (floating)
			type--;

		load(i, LEFT, i.reg0, type);
		load(i, RIGHT, i.reg1, type);

		if (floating)
		{
			constant(i, 4, type == 8 ? 0x7FF00000 : 0x7F800000);
			move(i, 5, 0);
			floatingKey(i, LEFT, type == 8);
			floatingKey(i, RIGHT, type == 8);
		}

		int test = type == 8 || i.iPar2 == Ops.C_BO ? SLTU : SLT;
		op(i, test, RESULT, RIGHT, LEFT);
		op(i, test, TEMP, LEFT, RIGHT);
		op(i, SUBU, COMPARE, RESULT, TEMP);

		if (type == 8)
		{
			imm(i, 4, RIGHT + 1, LEFT + 1, 4);
			emit(i, 0);
			op(i, SLT, RESULT, RIGHT + 1, LEFT + 1);
			op(i, SLT, TEMP, LEFT + 1, RIGHT + 1);
			op(i, SUBU, COMPARE, RESULT, TEMP);
		}

		if (floating)
		{
			// NaNs are unordered. Only != succeeds, even when the branch is inverted.
			imm(i, 4, 5, 0, 2);
			emit(i, 0);
			constant(i, COMPARE, i.iPar2 == Ops.C_GT || i.iPar2 == Ops.C_GE ? -1 : 1);
		}
	}

	private void call(Instruction i)
	{
		op(i, 9, RETURN, FUNCTION, 0);
		emit(i, 0);
	}

	@Override
	public void genReserveNativeStack(int size)
	{
		instruction(NATIVE_STACK).iPar2 = size;
	}

	@Override
	public void genStoreNativeParameter(int offset, int src, int type)
	{
		Instruction i = instruction(NATIVE_PARAMETER);
		i.iPar1 = type == StdTypes.T_LONG ? 8 : 4;
		i.iPar2 = offset;
		i.reg0 = src;
	}

	private void alignStack(Instruction i)
	{
		move(i, SAVED_STACK, STACK);
		constant(i, TEMP, -16);
		op(i, AND, STACK, STACK, TEMP);
	}

	private void external(Instruction i)
	{
		i.lPar = i.size;
		imm(i, 15, FUNCTION, 0, 0);
		imm(i, 9, FUNCTION, FUNCTION, 0);
		call(i);
	}

	private void nativeCall(Instruction i)
	{
		alignStack(i);

		if (r3000)
		{
			// o32 reserves four home slots below the stacked arguments.
			address(i, STACK, STACK, -32);

			for (int off = 0; off < i.iPar2; off += 4)
			{
				if (off < 16)
					read(i, 4 + off / 4, SAVED_STACK, off, 4);
				else
				{
					read(i, LEFT, SAVED_STACK, off, 4);
					write(i, LEFT, STACK, off, 4);
				}
			}
		}
		else if (n64 || r5900)
		{
			// o64 uses four argument registers and eight-byte home slots.
			// The R5900 n32 ABI uses eight registers without home slots.
			if (n64)
				address(i, STACK, STACK, -64);

			int offset = 0, index = 0;
			for (Param p = i.refMthd.param; p != null; p = p.nextParam)
			{
				int reg = n64 && index >= 4 ? LEFT : index + 4;
				boolean wide = p.type.baseType == StdTypes.T_LONG;

				if (wide)
				{
					read(i, RESULT, SAVED_STACK, offset, 8);
					join(i, reg, RESULT);
				}
				else
					read(i, reg, SAVED_STACK, offset, 4);

				if (n64 && index >= 4)
					memory(i, wide ? 63 : 43, reg, STACK, 8 * index + (wide ? 0 : 4));

				offset += stackBytes(wide ? 8 : 4);
				index++;
			}
		}
		else
		{
			// Allegrex EABI passes the first eight integer arguments in $4-$11.
			for (int off = 0; off < i.iPar2; off += 4)
				read(i, 4 + off / 4, SAVED_STACK, off, 4);
		}

		external(i);
		address(i, STACK, SAVED_STACK, stackBytes(i.iPar2));

		if (i.iPar1 == StdTypes.T_LONG)
			split(i, PRIMARY);
		else if (i.iPar1 == StdTypes.T_BOOL)
			imm(i, 12, PRIMARY, PRIMARY, 255);
		else
			convert(i, PRIMARY, i.iPar1);
	}

	private void join(Instruction i, int dst, int src)
	{
		op(i, 0x3C, TEMP, 0, src + 1); //dsll32
		op(i, 0x3C, dst, 0, src);
		op(i, 0x3E, dst, 0, dst); //dsrl32
		op(i, OR, dst, dst, TEMP);
	}

	private void split(Instruction i, int reg)
	{
		op(i, 0x3F, reg + 1, 0, reg); //dsra32
		op(i, 0, reg, 0, reg); //sll by zero sign-extends the low word
	}

	@Override
	public void finalizeInstructionAddresses(Mthd method, Instruction first, Object loc, int offset)
	{
		MIPSObject object = (MIPSObject) ctx.imgOut;
		int start = mem.getAddrAsInt(loc, offset) - mem.getBaseAddress();

		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_TFBUILD || i.type == SSADef.I_TFUPD2)
			{
				int distance = start + i.jDest.iPar3;
				i.replaceInt(0, order(0x3C000000 | RESULT << 16 | distance >>> 16));
				i.replaceInt(4, order(0x34000000 | RESULT << 21 | RESULT << 16 | (distance & 65535)));
			}
			else if (i.type == NATIVE_CALL)
				object.external(mem.getAddrAsInt(loc, offset + (int) i.lPar), i.refMthd.linkSymbol);
			else if (!r5900 && i.type == SSADef.I_MUL && i.iPar1 == 5)
				object.external(mem.getAddrAsInt(loc, offset + (int) i.lPar), "__mulsf3");
			else if (!r5900 && i.type == SSADef.I_CONV && (i.iPar1 == 5 || i.iPar2 == 5))
				object.external(mem.getAddrAsInt(loc, offset + (int) i.lPar), i.iPar1 == 5 ? "__floatsisf" : "__fixsfsi");
			else if (!n64 && i.iPar1 == 8 && (i.type == SSADef.I_DIV || i.type == SSADef.I_MOD))
				object.external(mem.getAddrAsInt(loc, offset + (int) i.lPar), i.type == SSADef.I_DIV ? "__divdi3" : "__moddi3");

			offset += i.size;
		}
	}

	private void binary(Instruction i, int operation)
	{
		int type = i.iPar1;
		load(i, LEFT, i.reg1, type);
		load(i, RIGHT, i.reg2, type);
		op(i, operation, RESULT, LEFT, RIGHT);

		if (type == 8)
		{
			op(i, operation, RESULT + 1, LEFT + 1, RIGHT + 1);

			if (operation == ADDU || operation == SUBU)
			{
				if (operation == ADDU)
					op(i, SLTU, TEMP, RESULT, LEFT);
				else
					op(i, SLTU, TEMP, LEFT, RIGHT);

				op(i, operation, RESULT + 1, RESULT + 1, TEMP);
			}
		}
		else
			convert(i, RESULT, type);

		store(i, i.reg0, RESULT, type);
	}

	private void multiply(Instruction i)
	{
		int type = i.iPar1;
		load(i, LEFT, i.reg1, type);
		load(i, RIGHT, i.reg2, type);
		op(i, 0x19, 0, LEFT, RIGHT); //multu
		op(i, 0x12, RESULT, 0, 0); //mflo

		if (type == 8)
		{
			op(i, 0x10, RESULT + 1, 0, 0); //mfhi
			emit(i, 0);
			emit(i, 0);
			op(i, 0x19, 0, LEFT + 1, RIGHT);
			op(i, 0x12, TEMP, 0, 0);
			op(i, ADDU, RESULT + 1, RESULT + 1, TEMP);
			emit(i, 0);
			op(i, 0x19, 0, LEFT, RIGHT + 1);
			op(i, 0x12, TEMP, 0, 0);
			op(i, ADDU, RESULT + 1, RESULT + 1, TEMP);
		}
		else
			convert(i, RESULT, type);

		store(i, i.reg0, RESULT, type);
	}

	private void divide(Instruction i)
	{
		int type = i.iPar1;

		if (type == 8 && !n64)
		{
			// R5900 has 64-bit registers but no ddiv instruction.
			if (r5900)
			{
				load(i, LEFT, i.reg1, type);
				load(i, RIGHT, i.reg2, type);
				join(i, 4, LEFT);
				join(i, 5, RIGHT);
			}
			else
			{
				load(i, 4, i.reg1, type);
				load(i, 6, i.reg2, type);
			}

			alignStack(i);

			if (r3000)
				address(i, STACK, STACK, -16);

			external(i);
			move(i, STACK, SAVED_STACK);

			if (r5900)
				split(i, PRIMARY);

			store(i, i.reg0, PRIMARY, type);
			return;
		}

		load(i, LEFT, i.reg1, type);
		load(i, RIGHT, i.reg2, type);

		if (type == 8)
		{
			join(i, LEFT, LEFT);
			join(i, RIGHT, RIGHT);
		}

		imm(i, 5, 0, RIGHT, 2);
		emit(i, 0);
		emit(i, 13); //break on division by zero
		op(i, type == 8 ? 0x1E : 0x1A, 0, LEFT, RIGHT);
		op(i, i.type == SSADef.I_DIV ? 0x12 : 0x10, RESULT, 0, 0);

		if (type == 8)
			split(i, RESULT);
		else
			convert(i, RESULT, type);

		store(i, i.reg0, RESULT, type);
	}

	private void shift(Instruction i, int operation)
	{
		int type = i.iPar1;
		load(i, LEFT, i.reg1, type);
		load(i, RIGHT, i.reg2, 4);

		if (type == 8 && n64)
		{
			join(i, LEFT, LEFT);
			op(i, operation + 16, RESULT, RIGHT, LEFT);
			split(i, RESULT);
		}
		else if (type == 8)
		{
			// For shifts below 32, first move the carry bits across the word
			// boundary. Splitting 32 - n into 1 and 31 - n also handles n=0.
			boolean left = operation == SLLV;
			int from = left ? 0 : 1, to = 1 - from;
			op(i, operation, RESULT + from, RIGHT, LEFT + from);
			op(i, left ? SLLV : SRLV, RESULT + to, RIGHT, LEFT + to);
			op(i, left ? 1 << 6 | 2 : 1 << 6, TEMP, 0, LEFT + from);
			op(i, NOR, TEMP + 1, RIGHT, 0);
			op(i, left ? SRLV : SLLV, TEMP, TEMP + 1, TEMP);
			op(i, OR, RESULT + to, RESULT + to, TEMP);
			imm(i, 12, TEMP, RIGHT, 32);
			imm(i, 4, 0, TEMP, 3);
			emit(i, 0);
			move(i, RESULT + to, RESULT + from);

			if (operation == SRAV)
				op(i, 31 << 6 | 3, RESULT + from, 0, LEFT + from);
			else
				move(i, RESULT + from, 0);
		}
		else
		{
			op(i, operation, RESULT, RIGHT, LEFT);
			convert(i, RESULT, type);
		}

		store(i, i.reg0, RESULT, type);
	}

	private void dereference(Instruction i)
	{
		load(i, LEFT, i.reg1, 4);
		load(i, RIGHT, i.reg2, 4);
		int size = i.iPar2 < 0 ? -i.iPar2 : i.iPar2;

		if (size == 1 || size == 2 || size == 4 || size == 8)
		{
			int shift = size == 1 ? 0 : size == 2 ? 1 : size == 4 ? 2 : 3;
			op(i, shift << 6, RESULT, 0, RIGHT);
			op(i, i.iPar2 < 0 ? SUBU : ADDU, RESULT, LEFT, RESULT);
		}
		else
		{
			constant(i, RESULT, i.iPar2);
			op(i, 0x19, 0, RIGHT, RESULT);
			op(i, 0x12, RESULT, 0, 0);
			op(i, ADDU, RESULT, LEFT, RESULT);
		}

		address(i, RESULT, RESULT, i.iPar1);
		store(i, i.reg0, RESULT, 4);
	}

	private void push(Instruction i, int type)
	{
		if (i.type == SSADef.I_PUSH)
			load(i, LEFT, i.reg0, type);
		else if (i.type == SSADef.I_PUSHim_l)
		{
			type = 8;
			constant(i, LEFT, (int) i.lPar);
			constant(i, LEFT + 1, (int) (i.lPar >>> 32));
		}
		else
			constant(i, LEFT, i.iPar2);

		int size = type == 8 || type == -2 ? 8 : 4;
		address(i, STACK, STACK, -stackBytes(size));
		write(i, LEFT, STACK, 0, type);
	}

	private void throwFrame(Instruction i)
	{
		if (i.type != SSADef.I_TFRESET)
		{
			emit(i, 0);
			emit(i, 0);
			op(i, ADDU, RESULT, BASE, RESULT);
		}

		address(i, RIGHT, FRAME, i.iPar1);

		if (i.type == SSADef.I_TFUPD2)
		{
			write(i, RESULT, RIGHT, 4, 4);
			return;
		}

		load(i, LEFT, i.reg0, 4);

		if (i.type == SSADef.I_TFRESET)
		{
			read(i, RESULT, RIGHT, 0, 4);
			write(i, RESULT, LEFT, 0, 4);
			return;
		}

		read(i, TEMP, LEFT, 0, 4);
		write(i, TEMP, RIGHT, 0, 4);
		write(i, RESULT, RIGHT, 4, 4);
		write(i, UNIT, RIGHT, 8, 4);
		write(i, INSTANCE, RIGHT, 12, 4);
		write(i, FRAME, RIGHT, 16, 4);
		write(i, STACK, RIGHT, 20, 4);
		write(i, 0, RIGHT, 24, 4);
		write(i, RIGHT, LEFT, 0, 4);
	}

	private void singlePrecision(Instruction i)
	{
		boolean multiply = i.type == SSADef.I_MUL;
		boolean integer = i.iPar1 != 5;
		load(i, 4, i.reg1, 4);

		if (multiply)
			load(i, 5, i.reg2, 4);

		if (integer)
		{
			// Never pass an exceptional operand to trunc.w.s.
			op(i, 1 << 6, RIGHT, 0, 4);
			constant(i, TEMP, 0x9E000000);
			op(i, SLTU, RESULT, RIGHT, TEMP);
			op(i, SUBU, RESULT, 0, RESULT);
			op(i, AND, 4, 4, RESULT);
		}

		if (r5900)
		{
			// The Emotion Engine converts to a word by truncating towards zero.
			emit(i, 0x44846000); //mtc1 a0,f12

			if (multiply)
			{
				emit(i, 0x44856800); //mtc1 a1,f13
				emit(i, 0x460D6002); //mul.s f0,f12,f13
			}
			else if (integer)
				emit(i, 0x46006024); //cvt.w.s f0,f12
			else
				emit(i, 0x46806020); //cvt.s.w f0,f12

			emit(i, 0x44020000); //mfc1 v0,f0
			emit(i, 0);
		}
		else
		{
			alignStack(i);

			if (r3000)
				address(i, STACK, STACK, -16);
			else if (n64)
				address(i, STACK, STACK, -32);

			if (!r3000 && (multiply || integer))
			{
				emit(i, 0x44846000); //mtc1 a0,f12

				if (multiply)
					emit(i, 0x44856800); //mtc1 a1,f13
			}

			external(i);
			move(i, STACK, SAVED_STACK);
		}

		if (integer)
		{
			// Java saturates out-of-range values and converts NaN to zero.
			load(i, LEFT, i.reg1, 4);
			op(i, 1 << 6, RIGHT, 0, LEFT);
			constant(i, TEMP, 0x9E000000);
			op(i, SLTU, RESULT, RIGHT, TEMP);
			imm(i, 5, RESULT, 0, 9);
			emit(i, 0);
			op(i, 31 << 6 | 3, LEFT, 0, LEFT);
			constant(i, TEMP, 0x7FFFFFFF);
			op(i, XOR, PRIMARY, LEFT, TEMP);
			constant(i, TEMP, 0xFF000000);
			op(i, SLTU, RESULT, TEMP, RIGHT);
			address(i, RESULT, RESULT, -1);
			op(i, AND, PRIMARY, PRIMARY, RESULT);
			convert(i, PRIMARY, i.iPar1);
		}
		else if (!r3000 && !r5900)
		{
			emit(i, 0x44020000); //mfc1 v0,f0
			emit(i, 0);
		}

		store(i, i.reg0, PRIMARY, 4);
	}

	private void lower(Instruction i)
	{
		int type = i.iPar1;

		if (i.type == SSADef.I_MUL && type == 5 || i.type == SSADef.I_CONV &&
				(type == 5 && i.iPar2 >= 1 && i.iPar2 <= 4 || i.iPar2 == 5 && type >= 1 && type <= 4))
		{
			singlePrecision(i);
			return;
		}

		// Move floats and doubles as raw words, preserving NaN payloads and signed zero.
		if (i.type > 0 && (i.type & SSADef.IP_size) != 0 && (type == 5 || type == 9))
		{
			int code = i.type & SSADef.ICODEMASK;
			if (code >= (SSADef.I_AND & SSADef.ICODEMASK) && code <= (SSADef.I_DECmem & SSADef.ICODEMASK) ||
					i.type == SSADef.I_CONV)
				fatalError("MIPS floating-point operations are unsupported");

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
					fatalError("MIPS native assembly requires MAGIC.inline32 instruction words");
				break;

			case SSADef.I_ENTER:
			case SSADef.I_ENTERINL:
				enter(i);
				break;
			case SSADef.I_LEAVE:
			case SSADef.I_LEAVEINL:
				leave(i);
				break;

			case SAVE_CONTEXT:
				address(i, STACK, STACK, -alignment);
				write(i, UNIT, STACK, 0, -2);
				break;
			case RESTORE_CONTEXT:
				read(i, UNIT, STACK, 0, -2);
				address(i, STACK, STACK, alignment);
				break;

			case NATIVE_STACK:
				address(i, STACK, STACK, -stackBytes(i.iPar2));
				break;
			case NATIVE_PARAMETER:
				load(i, LEFT, i.reg0, type);
				write(i, LEFT, STACK, stackBytes(i.iPar2), type);
				break;
			case NATIVE_CALL:
				nativeCall(i);
				break;

			case IMAGE_ADDRESS:
				address(i, RESULT, BASE, i.iPar2);
				store(i, i.reg0, RESULT, 4);
				break;

			case SSADef.I_LOADnp:
			case SSADef.I_LOADim_i:
			case SSADef.I_LOADim_p:
			case SSADef.I_LOADim_l:
				if (i.type == SSADef.I_LOADim_p)
					type = -1;

				int dst = assigned(i.reg0, RESULT);
				constant(i, dst, i.type == SSADef.I_LOADim_l ? (int) i.lPar : i.iPar2);

				if (type == 8 || type == -2)
					constant(i, RESULT + 1, (int) (i.lPar >>> 32));

				store(i, i.reg0, dst, type);
				break;

			case SSADef.I_LOADaddr:
				int base = operand(i, LEFT, i.reg1, 4);
				dst = assigned(i.reg0, RESULT);
				address(i, dst, base, i.reg1 == SSADef.R_BASE && type >= 0 ? alignment + stackBytes(type) : type);
				store(i, i.reg0, dst, 4);
				break;

			case SSADef.I_LOADval:
			case SSADef.I_LOADcmplx:
				base = operand(i, LEFT, i.reg1, 4);
				dst = assigned(i.reg0, RESULT);
				read(i, dst, base, i.iPar2, type);
				store(i, i.reg0, dst, type);
				break;

			case SSADef.I_ASSIGN:
			case SSADef.I_ASSIGNcmplx:
				base = operand(i, LEFT, i.reg0, 4);
				int value = operand(i, RIGHT, i.reg1, type);
				write(i, value, base, i.iPar2, type);
				break;

			case SSADef.I_COPY:
				load(i, LEFT, i.reg1, type);
				store(i, i.reg0, LEFT, type);
				break;

			case SSADef.I_CONV:
				if (i.iPar2 == 5 || i.iPar2 == 9)
					fatalError("MIPS floating-point operations are unsupported");

				load(i, LEFT, i.reg1, i.iPar2);
				convert(i, LEFT, type);

				if (type == 8 && i.iPar2 != 8)
					op(i, 31 << 6 | 3, LEFT + 1, 0, LEFT);

				store(i, i.reg0, LEFT, type);
				break;

			case SSADef.I_ADD:
				binary(i, ADDU);
				break;
			case SSADef.I_SUB:
				binary(i, SUBU);
				break;
			case SSADef.I_AND:
				binary(i, AND);
				break;
			case SSADef.I_OR:
				binary(i, OR);
				break;
			case SSADef.I_XOR:
				binary(i, XOR);
				break;
			case SSADef.I_MUL:
				multiply(i);
				break;
			case SSADef.I_DIV:
			case SSADef.I_MOD:
				divide(i);
				break;
			case SSADef.I_SHL:
				shift(i, SLLV);
				break;
			case SSADef.I_SHRL:
				shift(i, SRLV);
				break;
			case SSADef.I_SHRA:
				shift(i, SRAV);
				break;

			case SSADef.I_NEG:
			case SSADef.I_NOT:
			case SSADef.I_BINV:
				load(i, LEFT, i.reg1, type);

				if (i.type == SSADef.I_BINV)
					imm(i, 14, RESULT, LEFT, 1);
				else
				{
					int code = i.type == SSADef.I_NEG ? SUBU : NOR;
					op(i, code, RESULT, 0, LEFT);

					if (type == 8)
					{
						op(i, code, RESULT + 1, 0, LEFT + 1);

						if (code == SUBU)
						{
							op(i, SLTU, TEMP, 0, LEFT);
							op(i, SUBU, RESULT + 1, RESULT + 1, TEMP);
						}
					}
					else
						convert(i, RESULT, type);
				}

				store(i, i.reg0, RESULT, type);
				break;

			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				load(i, LEFT, i.reg0, 4);
				read(i, RESULT, LEFT, 0, type);
				boolean increment = i.type == SSADef.I_INCmem;
				address(i, RESULT, RESULT, increment ? 1 : -1);

				if (type == 8)
				{
					if (!increment)
						op(i, NOR, TEMP, RESULT, 0);

					imm(i, 11, TEMP, increment ? RESULT : TEMP, 1);
					op(i, increment ? ADDU : SUBU, RESULT + 1, RESULT + 1, TEMP);
				}

				write(i, RESULT, LEFT, 0, type);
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
				emit(i, 13);
				break;
			case SSADef.I_JUMP:
				emit(i, 0);
				emit(i, 0);
				break;

			case NULL_INTERFACE_ARG:
				address(i, STACK, STACK, -stackBytes(8));
				write(i, 0, STACK, 0, 4);
				write(i, 0, STACK, 4, 4);
				break;
			case SSADef.I_PUSH:
			case SSADef.I_PUSHnp:
			case SSADef.I_PUSHim_i:
			case SSADef.I_PUSHim_l:
				push(i, type);
				break;
			case SSADef.I_POP:
				read(i, LEFT, STACK, 0, type);
				address(i, STACK, STACK, stackBytes(type == 8 || type == -2 ? 8 : 4));
				store(i, i.reg0, LEFT, type);
				break;

			case SSADef.I_CALLim_p:
				emit(i, 0);
				emit(i, 0);
				addToCodeRefFixupList(i, 0);
				op(i, ADDU, FUNCTION, BASE, FUNCTION);
				call(i);
				break;

			case SSADef.I_MOVEMAP:
				if (i.reg0 != SSADef.R_PRIR)
					write(i, PRIMARY, FRAME, registers[i.reg0] - locals + 4, 4);
				else
					move(i, PRIMARY + 1, PRIMARY);
				break;

			case SSADef.I_CALLind:
				load(i, LEFT, i.reg0, -2);
				read(i, RIGHT, LEFT + 1, type, 4);
				op(i, ADDU, RIGHT, UNIT, RIGHT);
				read(i, FUNCTION, RIGHT, 0, 4);
				address(i, FUNCTION, FUNCTION, ctx.codeStart);
				call(i);
				break;
			case SSADef.I_CALL:
				load(i, LEFT, i.reg0, 4);
				read(i, FUNCTION, LEFT, type, 4);
				address(i, FUNCTION, FUNCTION, ctx.codeStart);
				call(i);
				break;

			case SSADef.I_BOUND:
				load(i, LEFT, i.reg0, 4);
				load(i, RIGHT, i.reg1, 4);
				read(i, LEFT, LEFT, type, 4);
				op(i, SLTU, TEMP, RIGHT, LEFT);
				op(i, SUBU, COMPARE, 0, TEMP);
				break;
			case SSADef.I_DEREF:
				dereference(i);
				break;

			default:
				fatalError("Unsupported MIPS SSA instruction " + (i.type & SSADef.ICODEMASK));
		}
	}
}

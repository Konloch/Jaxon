/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.ppc;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSA;
import sjc.backend.ssa.SSADef;
import sjc.compbase.Marks;
import sjc.compbase.Mthd;
import sjc.compbase.Ops;
import sjc.compbase.StdTypes;
import sjc.output.PPCObject;

/**
 * SSA lowering for the 32-bit PowerPC EABI.
 * r1 remains aligned for C calls. Java arguments grow down from r28 inside
 * the current frame, r29 addresses locals and r30/r31 hold class and this.
 *
 * @author Konloch
 * @date 12/18/2026
 */
public class PPC extends SSA
{
	private static final int IMAGE_ADDRESS = -2, NATIVE_STACK = -3, NATIVE_PARAMETER = -4, NATIVE_CALL = -5;
	private static final int STACK = 1, PRIMARY = 3, LEFT = 6, RIGHT = 8, RESULT = 10, TEMP = 12;
	private static final int ARGS = 28, FRAME = 29, UNIT = 30, INSTANCE = 31;
	private static final int LWZ = 0x80000000, STW = 0x90000000, ADDI = 0x38000000;
	private static final int ADD = 0x7C000214, SUBF = 0x7C000050, MULLW = 0x7C0001D6;
	private static final int AND = 0x7C000038, OR = 0x7C000378, XOR = 0x7C000278;
	private static final int CMPW = 0x7C000000, CMPLW = 0x7C000040;
	private static final int INVERT_FLOAT = 0x100;
	private final boolean registers64;
	private int[] registers = new int[64];
	private int locals, spills, arguments;

	public PPC()
	{
		this(false);
	}

	public PPC(boolean registers64)
	{
		super(4);

		this.registers64 = registers64;
		bigEndian = true;
		needsAlignedVrbls = true;
		maxInstrCodeSize = 128;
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
			int op = condition & ~INVERT_FLOAT;
			super.genComp(left, right, type, op);
			return super.comparisonCondition(type, op, (condition & INVERT_FLOAT) == 0);
		}

		return super.genComp(left, right, type, condition);
	}

	@Override
	public void putRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		super.putRef(loc, offset, ptr, ptrOff);

		if (loc != null && ctx.imgOut instanceof PPCObject)
			((PPCObject) ctx.imgOut).reference(mem.getAddrAsInt(loc, offset), ptr != null);
	}

	@Override
	public void putCodeRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		int distance = mem.getAddrAsInt(ptr, ptrOff) - mem.getAddrAsInt(loc, offset);
		if (!fitsBranch(distance))
			fatalError("PowerPC direct call out of range");

		mem.putInt(loc, offset, 0x48000001 | distance & 0x03FFFFFC);
	}

	@Override
	public void genLoadVarAddr(int dst, int src, Object loc, int off)
	{
		if (src != 0 || loc == null)
		{
			super.genLoadVarAddr(dst, src, loc, off);
			return;
		}

		Instruction i = getUnlinkedInstruction();
		i.type = IMAGE_ADDRESS;
		i.reg0 = dst;
		i.iPar1 = mem.getAddrAsInt(loc, off);
		appendInstruction(i);
	}

	@Override
	public void genLoadConstUnitContext(int dst, Object loc)
	{
		genLoadVarAddr(dst, 0, loc, 0);
	}

	@Override
	public void genReserveNativeStack(int size)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_STACK;
		i.iPar2 = size;
		appendInstruction(i);
	}

	@Override
	public void genStoreNativeParameter(int offset, int src, int type)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_PARAMETER;
		i.reg0 = src;
		i.iPar2 = offset;
		appendInstruction(i);
	}

	public void genLinkCall(Mthd target)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_CALL;
		i.refMthd = target;
		i.iPar1 = target.retType.baseType;
		i.iPar2 = target.parSize;
		appendInstruction(i);
	}

	@Override
	public void finalizeInstructionAddresses(Mthd method, Instruction first, Object loc, int offset)
	{
		PPCObject object = (PPCObject) ctx.imgOut;
		int start = mem.getAddrAsInt(loc, offset);

		for (Instruction i = first; i != null; i = i.next)
		{
			int address = start + i.iPar3;

			if (i.type == IMAGE_ADDRESS)
				object.constant(address, i.iPar1);
			else if (i.type == SSADef.I_TFBUILD || i.type == SSADef.I_TFUPD2)
				object.constant(address, start + i.jDest.iPar3);
			else if (i.type == NATIVE_CALL)
				object.external(address + (int) i.lPar, i.refMthd.linkSymbol);
			else if (i.iPar1 == 8 && !registers64)
			{
				String name = helper(i.type);

				if (name != null)
					object.external(address + (int) i.lPar, name);
			}
		}
	}

	@Override
	public void finalizeInstructions(Instruction first)
	{
		allocateRegisters(first);

		int offset = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			i.iPar3 = offset;
			lower(i);
			offset += i.size;
		}

		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type != SSADef.I_JUMP)
				continue;

			int distance = i.jDest.iPar3 - i.iPar3;

			if (i.iPar1 == SSADef.CC_AL && fitsBranch(distance))
				replace(i, 0, 0x48000000 | distance & 0x03FFFFFC);
			else if (i.iPar1 != SSADef.CC_AL && distance >= -32768 && distance < 32768)
				replace(i, 0, condition(i.iPar1) | distance & 0xFFFC);
			else
				fatalError("PowerPC branch out of range");
		}
	}

	private void allocateRegisters(Instruction first)
	{
		if (regCnt > registers.length)
			registers = new int[regCnt * 2];

		// A register stays live through calls in its own pair of frame slots.
		spills = arguments = 0;
		int depth = 0, pushed = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			switch (i.type)
			{
				case SSADef.I_ALLOCREG:
					depth += 8;
					registers[i.reg0] = -depth;

					if (depth > spills)
						spills = depth;
					break;

				case SSADef.I_KILLREG:
					depth -= 8;
					break;

				case SSADef.I_PUSH:
				case SSADef.I_PUSHim_i:
				case SSADef.I_PUSHnp:
					pushed += pair(i.iPar1) ? 8 : 4;
					break;

				case SSADef.I_PUSHim_l:
					pushed += 8;
					break;

				case SSADef.I_POP:
					pushed -= pair(i.iPar1) ? 8 : 4;
					break;

				case NATIVE_STACK:
					pushed += i.iPar2;
					break;

				case NATIVE_CALL:
				case SSADef.I_CALL:
				case SSADef.I_CALLind:
				case SSADef.I_CALLim_p:
				case SSADef.I_LEAVEINL:
					pushed -= i.iPar2;
					break;
			}

			if (pushed > arguments)
				arguments = pushed;
		}

		if (depth != 0)
			fatalError("PowerPC unbalanced SSA registers");
	}

	private boolean fitsBranch(int distance)
	{
		return (distance & 3) == 0 && distance >= -0x2000000 && distance < 0x2000000;
	}

	private int condition(int condition)
	{
		switch (condition)
		{
			case SSADef.CC_EQ:
				return 0x41820000;
			case SSADef.CC_NE:
				return 0x40820000;
			case SSADef.CC_BO:
			case SSADef.CC_LW:
				return 0x41800000;
			case SSADef.CC_GE:
				return 0x40800000;
			case SSADef.CC_GT:
				return 0x41810000;
			case SSADef.CC_LE:
				return 0x40810000;
		}

		fatalError("PowerPC invalid branch condition");
		return 0;
	}

	private void replace(Instruction i, int offset, int opcode)
	{
		i.code[offset] = (byte) (opcode >>> 24);
		i.code[offset + 1] = (byte) (opcode >>> 16);
		i.code[offset + 2] = (byte) (opcode >>> 8);
		i.code[offset + 3] = (byte) opcode;
	}

	private void emit(Instruction i, int opcode)
	{
		replace(i, i.size, opcode);
		i.size += 4;
	}

	private void d(Instruction i, int opcode, int reg, int base, int offset)
	{
		if (offset < -32768 || offset > 32767)
			fatalError("PowerPC displacement out of range");

		emit(i, opcode | reg << 21 | base << 16 | offset & 65535);
	}

	private void x(Instruction i, int opcode, int first, int second, int third)
	{
		emit(i, opcode | first << 21 | second << 16 | third << 11);
	}

	private void move(Instruction i, int dst, int src)
	{
		if (dst != src)
			x(i, OR, src, dst, src);
	}

	private void immediate(Instruction i, int dst, int value)
	{
		if (value >= -32768 && value <= 32767)
			d(i, ADDI, dst, 0, value);
		else
		{
			emit(i, 0x3C000000 | dst << 21 | value >>> 16);

			if ((value & 65535) != 0)
				emit(i, 0x60000000 | dst << 21 | dst << 16 | value & 65535);
		}
	}

	private void imageAddress(Instruction i, int dst)
	{
		emit(i, 0x3C000000 | dst << 21);
		emit(i, 0x60000000 | dst << 21 | dst << 16);
	}

	private void address(Instruction i, int dst, int base, int offset)
	{
		if (offset >= -32768 && offset <= 32767)
			d(i, ADDI, dst, base, offset);
		else
		{
			immediate(i, TEMP, offset);
			x(i, ADD, dst, base, TEMP);
		}
	}

	private int special(int reg)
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
				return ARGS;
		}

		fatalError("PowerPC invalid special register");
		return 0;
	}

	private void load(Instruction i, int dst, int reg, int part)
	{
		if (reg >= SSADef.R_GPRS)
			d(i, LWZ, dst, FRAME, registers[reg] - locals + part * 4);
		else
			move(i, dst, special(reg) + part);
	}

	private void store(Instruction i, int reg, int src, int part)
	{
		if (reg >= SSADef.R_GPRS)
			d(i, STW, src, FRAME, registers[reg] - locals + part * 4);
		else
			move(i, special(reg) + part, src);
	}

	private boolean pair(int type)
	{
		return type == 8 || type == 9 || type == -2;
	}

	private boolean floating(int type)
	{
		return type == 5 || type == 9;
	}

	private void read(Instruction i, int dst, int reg, int type)
	{
		load(i, dst, reg, 0);

		if (pair(type))
			load(i, dst + 1, reg, 1);
	}

	private void write(Instruction i, int reg, int src, int type)
	{
		store(i, reg, src, 0);

		if (pair(type))
			store(i, reg, src + 1, 1);
	}

	private void enter(Instruction i)
	{
		if ((i.refMthd.marker & (Marks.K_INTR | Marks.K_NTCB)) != 0)
		{
			fatalError("PowerPC interrupt and native callback entries are unsupported");
			return;
		}

		locals = i.iPar1;
		// Keep an aligned doubleword above the linkage area for transfers to and from FPRs.
		int frame = (16 + locals + spills + arguments + 16 + 15) & ~15;
		if (frame > 32752)
			fatalError("PowerPC frame exceeds short displacement range");

		emit(i, 0x7C0802A6); //mflr r0
		d(i, 0x94000000, STACK, STACK, -frame); //stwu r1,-frame(r1)
		d(i, STW, FRAME, STACK, frame - 16);
		d(i, ADDI, FRAME, STACK, frame - 16);
		d(i, STW, ARGS, FRAME, 4);
		d(i, STW, 0, FRAME, 8);
		d(i, ADDI, ARGS, FRAME, -locals - spills);

		if (locals != 0)
		{
			immediate(i, LEFT, locals / 4);
			emit(i, 0x7C0903A6 | LEFT << 21); //mtctr
			immediate(i, RIGHT, 0);
			d(i, ADDI, LEFT, FRAME, -locals);
			d(i, STW, RIGHT, LEFT, 0);
			d(i, ADDI, LEFT, LEFT, 4);
			emit(i, 0x4200FFF8); //bdnz -8
		}
	}

	private void leave(Instruction i)
	{
		d(i, LWZ, 0, FRAME, 8);
		d(i, LWZ, ARGS, FRAME, 4);

		if (i.iPar2 != 0)
			d(i, ADDI, ARGS, ARGS, i.iPar2);

		d(i, ADDI, STACK, FRAME, 16);
		d(i, LWZ, FRAME, FRAME, 0);
		emit(i, 0x7C0803A6); //mtlr r0

		if (i.type == SSADef.I_LEAVEINL)
			locals = i.refMthd.varSize;
		else
			emit(i, 0x4E800020); //blr
	}

	private void convert(Instruction i, int reg, int type)
	{
		switch (type)
		{
			case 1:
				x(i, 0x7C000774, reg, reg, 0); //extsb
				break;
			case 2:
				x(i, 0x7C000734, reg, reg, 0); //extsh
				break;
			case 3:
				mask(i, reg, 16);
				break;
		}
	}

	private void mask(Instruction i, int reg, int bits)
	{
		emit(i, 0x5400003E | reg << 21 | reg << 16 | (32 - bits) << 6);
	}

	private void memory(Instruction i, int type, boolean read, int reg, int base)
	{
		switch (type)
		{
			case 1:
				d(i, read ? 0x88000000 : 0x98000000, reg, base, 0);

				if (read)
					convert(i, reg, type);
				break;
			case 2:
				d(i, read ? 0xA8000000 : 0xB0000000, reg, base, 0);
				break;
			case 3:
				d(i, read ? 0xA0000000 : 0xB0000000, reg, base, 0);
				break;
			case 8:
			case 9:
				// Longs and doubles use a low/high register pair and big-endian memory.
				d(i, read ? LWZ : STW, reg + 1, base, 0);
				d(i, read ? LWZ : STW, reg, base, 4);
				break;
			case -2:
				d(i, read ? LWZ : STW, reg, base, 0);
				d(i, read ? LWZ : STW, reg + 1, base, 4);
				break;
			case 4:
			case 5:
			case -1:
				d(i, read ? LWZ : STW, reg, base, 0);
				break;
			default:
				fatalError("PowerPC invalid memory access type " + type);
		}
	}

	private void push(Instruction i)
	{
		int type = i.iPar1;

		if (i.type == SSADef.I_PUSH)
			read(i, LEFT, i.reg0, type);
		else if (i.type == SSADef.I_PUSHim_l)
		{
			type = 8;
			immediate(i, LEFT, (int) i.lPar);
			immediate(i, LEFT + 1, (int) (i.lPar >> 32));
		}
		else if (i.type == SSADef.I_PUSHnp)
		{
			type = -1;
			immediate(i, LEFT, 0);
		}
		else
			immediate(i, LEFT, i.iPar2);

		d(i, ADDI, ARGS, ARGS, pair(type) ? -8 : -4);
		memory(i, type, false, LEFT, ARGS);
	}

	private void nativeCall(Instruction i)
	{
		for (int n = 0; n < i.iPar2; n += 4)
			d(i, LWZ, PRIMARY + n / 4, ARGS, n);

		if (i.iPar2 != 0)
			d(i, ADDI, ARGS, ARGS, i.iPar2);

		i.lPar = i.size;
		emit(i, 0x48000001); //bl symbol

		if (i.iPar1 == StdTypes.T_LONG)
		{
			move(i, TEMP, PRIMARY);
			move(i, PRIMARY, PRIMARY + 1);
			move(i, PRIMARY + 1, TEMP);
		}
		else if (i.iPar1 == StdTypes.T_BOOL)
			mask(i, PRIMARY, 8);
		else
			convert(i, PRIMARY, i.iPar1);
	}

	private String helper(int type)
	{
		switch (type)
		{
			case SSADef.I_DIV:
				return "__divdi3";
			case SSADef.I_MOD:
				return "__moddi3";
			case SSADef.I_SHL:
				return "__ashldi3";
			case SSADef.I_SHRL:
				return "__lshrdi3";
			case SSADef.I_SHRA:
				return "__ashrdi3";
		}

		return null;
	}

	private void longHelper(Instruction i)
	{
		// The EABI places the most significant word first in each register pair.
		load(i, 3, i.reg1, 1);
		load(i, 4, i.reg1, 0);

		if (i.type == SSADef.I_DIV || i.type == SSADef.I_MOD)
		{
			load(i, 5, i.reg2, 1);
			load(i, 6, i.reg2, 0);
			x(i, OR, 5, TEMP, 6);
			d(i, 0x0C800000, 0, TEMP, 0); //tweqi
		}
		else
		{
			load(i, 5, i.reg2, 0);
			mask(i, 5, 6);
		}

		i.lPar = i.size;
		emit(i, 0x48000001);
		store(i, i.reg0, 4, 0);
		store(i, i.reg0, 3, 1);
	}

	private void loadFloat(Instruction i, int dst, int src, int type)
	{
		read(i, LEFT, src, type);

		if (type == 9)
		{
			d(i, STW, LEFT + 1, STACK, 8);
			d(i, STW, LEFT, STACK, 12);
			d(i, 0xC8000000, dst, STACK, 8); //lfd
		}
		else
		{
			d(i, STW, LEFT, STACK, 8);
			d(i, 0xC0000000, dst, STACK, 8); //lfs
		}
	}

	private void storeFloat(Instruction i)
	{
		if (i.iPar1 == 9)
		{
			d(i, 0xD8000000, 1, STACK, 8); //stfd
			d(i, LWZ, RESULT + 1, STACK, 8);
			d(i, LWZ, RESULT, STACK, 12);
		}
		else
		{
			d(i, 0xD0000000, 1, STACK, 8); //stfs
			d(i, LWZ, RESULT, STACK, 8);
		}

		write(i, i.reg0, RESULT, i.iPar1);
	}

	private void floatConvert(Instruction i)
	{
		if (i.iPar1 == 8 || i.iPar2 == 8)
		{
			fatalError("PowerPC long floating point conversion is unsupported");
			return;
		}

		if (floating(i.iPar2))
			loadFloat(i, 1, i.reg1, i.iPar2);
		else
		{
			// Subtract 2^52 + 2^31 from a double with the biased integer in its low word.
			load(i, LEFT, i.reg1, 0);
			immediate(i, RIGHT, 0x43300000);
			d(i, STW, RIGHT, STACK, 8);
			emit(i, 0x6CC68000); //xoris r6,r6,0x8000
			d(i, STW, LEFT, STACK, 12);
			d(i, 0xC8000000, 1, STACK, 8);
			immediate(i, RIGHT, 0x80000000);
			d(i, STW, RIGHT, STACK, 12);
			d(i, 0xC8000000, 2, STACK, 8);
			emit(i, 0xFC211028); //fsub f1,f1,f2
		}

		if (floating(i.iPar1))
			storeFloat(i);
		else
		{
			emit(i, 0xFC010800); //fcmpu cr0,f1,f1
			emit(i, 0xFC20081E); //fctiwz f1,f1
			d(i, 0xD8000000, 1, STACK, 8);
			d(i, LWZ, RESULT, STACK, 12);
			emit(i, 0x40830008); //bnu
			immediate(i, RESULT, 0); //NaN
			convert(i, RESULT, i.iPar1);
			write(i, i.reg0, RESULT, i.iPar1);
		}
	}

	private void floatingOp(Instruction i)
	{
		int type = i.iPar1, precision = type == 9 ? 0x04000000 : 0;
		loadFloat(i, 1, i.type == SSADef.I_CMP ? i.reg0 : i.reg1, type);

		if (i.type != SSADef.I_NEG)
			loadFloat(i, 2, i.type == SSADef.I_CMP ? i.reg1 : i.reg2, type);

		switch (i.type)
		{
			case SSADef.I_ADD:
				emit(i, 0xEC21102A | precision);
				break;
			case SSADef.I_SUB:
				emit(i, 0xEC211028 | precision);
				break;
			case SSADef.I_MUL:
				emit(i, 0xEC2100B2 | precision);
				break;
			case SSADef.I_DIV:
				emit(i, 0xEC211024 | precision);
				break;
			case SSADef.I_NEG:
				emit(i, 0xFC200850);
				break;
			case SSADef.I_CMP:
				emit(i, 0xFC011000); //fcmpu cr0,f1,f2

				// bge and ble test the absence of LT and GT. Exclude unordered comparisons.
				if (i.iPar2 == Ops.C_GE)
					emit(i, 0x4C001B82); //cror lt,lt,un
				else if (i.iPar2 == Ops.C_LE)
					emit(i, 0x4C211B82); //cror gt,gt,un
				return;
			default:
				fatalError("PowerPC unsupported floating point operation " + i.type);
				return;
		}

		storeFloat(i);
	}

	private void combine(Instruction i, int reg)
	{
		emit(i, 0x7800000E | (reg + 1) << 21 | reg << 16); //rldimi reg,high,32,0
	}

	private void split(Instruction i)
	{
		emit(i, 0x78000022 | RESULT << 21 | (RESULT + 1) << 16); //srdi high,result,32
	}

	private void binary64(Instruction i)
	{
		read(i, LEFT, i.reg1, 8);
		combine(i, LEFT);

		if (i.type == SSADef.I_SHL || i.type == SSADef.I_SHRL || i.type == SSADef.I_SHRA)
		{
			load(i, RIGHT, i.reg2, 0);
			mask(i, RIGHT, 6);
		}
		else
		{
			read(i, RIGHT, i.reg2, 8);
			combine(i, RIGHT);
		}

		switch (i.type)
		{
			case SSADef.I_ADD:
				x(i, ADD, RESULT, LEFT, RIGHT);
				break;
			case SSADef.I_SUB:
				x(i, SUBF, RESULT, RIGHT, LEFT);
				break;
			case SSADef.I_MUL:
				x(i, 0x7C0001D2, RESULT, LEFT, RIGHT); //mulld
				break;
			case SSADef.I_DIV:
			case SSADef.I_MOD:
				d(i, 0x08800000, 0, RIGHT, 0); //tdeqi
				d(i, 0x2C200000, 0, RIGHT, -1);
				emit(i, 0x4082000C); //bne divd
				x(i, 0x7C0000D0, RESULT, LEFT, 0); //neg also handles MIN_VALUE
				emit(i, 0x48000008);
				x(i, 0x7C0003D2, RESULT, LEFT, RIGHT); //divd

				if (i.type == SSADef.I_MOD)
				{
					x(i, 0x7C0001D2, RESULT, RESULT, RIGHT);
					x(i, SUBF, RESULT, RESULT, LEFT);
				}
				break;
			case SSADef.I_AND:
			case SSADef.I_OR:
			case SSADef.I_XOR:
				x(i, i.type == SSADef.I_AND ? AND : i.type == SSADef.I_OR ? OR : XOR, LEFT, RESULT, RIGHT);
				break;
			case SSADef.I_SHL:
			case SSADef.I_SHRL:
			case SSADef.I_SHRA:
				x(i, i.type == SSADef.I_SHL ? 0x7C000036 : i.type == SSADef.I_SHRL ? 0x7C000436 : 0x7C000634, LEFT, RESULT, RIGHT);
				break;
			default:
				fatalError("PowerPC unsupported long operation " + i.type);
				return;
		}

		split(i);
		write(i, i.reg0, RESULT, 8);
	}

	private void binary(Instruction i)
	{
		boolean wide = i.iPar1 == 8;

		if (wide && registers64)
		{
			binary64(i);
			return;
		}

		if (wide && helper(i.type) != null)
		{
			longHelper(i);
			return;
		}

		read(i, LEFT, i.reg1, i.iPar1);
		read(i, RIGHT, i.reg2, i.iPar1);

		switch (i.type)
		{
			case SSADef.I_ADD:
				x(i, wide ? 0x7C000014 : ADD, RESULT, LEFT, RIGHT);

				if (wide)
					x(i, 0x7C000114, RESULT + 1, LEFT + 1, RIGHT + 1); //adde
				break;
			case SSADef.I_SUB:
				x(i, wide ? 0x7C000010 : SUBF, RESULT, RIGHT, LEFT);

				if (wide)
					x(i, 0x7C000110, RESULT + 1, RIGHT + 1, LEFT + 1); //subfe
				break;
			case SSADef.I_MUL:
				x(i, MULLW, RESULT, LEFT, RIGHT);

				if (wide)
				{
					x(i, 0x7C000016, RESULT + 1, LEFT, RIGHT); //mulhwu
					x(i, MULLW, TEMP, LEFT, RIGHT + 1);
					x(i, ADD, RESULT + 1, RESULT + 1, TEMP);
					x(i, MULLW, TEMP, LEFT + 1, RIGHT);
					x(i, ADD, RESULT + 1, RESULT + 1, TEMP);
				}
				break;
			case SSADef.I_DIV:
			case SSADef.I_MOD:
				d(i, 0x0C800000, 0, RIGHT, 0); //tweqi
				d(i, 0x2C000000, 0, RIGHT, -1);
				emit(i, 0x4082000C); //bne divw
				x(i, 0x7C0000D0, RESULT, LEFT, 0); //neg also handles MIN_VALUE
				emit(i, 0x48000008);
				x(i, 0x7C0003D6, RESULT, LEFT, RIGHT); //divw

				if (i.type == SSADef.I_MOD)
				{
					x(i, MULLW, RESULT, RESULT, RIGHT);
					x(i, SUBF, RESULT, RESULT, LEFT);
				}
				break;
			case SSADef.I_AND:
			case SSADef.I_OR:
			case SSADef.I_XOR:
				int op = i.type == SSADef.I_AND ? AND : i.type == SSADef.I_OR ? OR : XOR;
				x(i, op, LEFT, RESULT, RIGHT);

				if (wide)
					x(i, op, LEFT + 1, RESULT + 1, RIGHT + 1);
				break;
			case SSADef.I_SHL:
			case SSADef.I_SHRL:
			case SSADef.I_SHRA:
				mask(i, RIGHT, 5);
				x(i, i.type == SSADef.I_SHL ? 0x7C000030 : i.type == SSADef.I_SHRL ? 0x7C000430 : 0x7C000630, LEFT, RESULT, RIGHT);
				break;
		}

		convert(i, RESULT, i.iPar1);
		write(i, i.reg0, RESULT, i.iPar1);
	}

	private void unary(Instruction i)
	{
		read(i, LEFT, i.reg1, i.iPar1);

		if (i.type == SSADef.I_BINV)
			emit(i, 0x68000001 | LEFT << 21 | RESULT << 16);
		else if (i.type == SSADef.I_NEG)
		{
			if (i.iPar1 == 8 && registers64)
			{
				combine(i, LEFT);
				x(i, 0x7C0000D0, RESULT, LEFT, 0);
				split(i);
			}
			else if (i.iPar1 == 8)
			{
				d(i, 0x20000000, RESULT, LEFT, 0); //subfic
				x(i, 0x7C000190, RESULT + 1, LEFT + 1, 0); //subfze
			}
			else
				x(i, 0x7C0000D0, RESULT, LEFT, 0);
		}
		else
		{
			x(i, 0x7C0000F8, LEFT, RESULT, LEFT);

			if (i.iPar1 == 8)
				x(i, 0x7C0000F8, LEFT + 1, RESULT + 1, LEFT + 1);
		}

		convert(i, RESULT, i.iPar1);
		write(i, i.reg0, RESULT, i.iPar1);
	}

	private void increment(Instruction i)
	{
		boolean inc = i.type == SSADef.I_INCmem;
		load(i, LEFT, i.reg0, 0);
		memory(i, i.iPar1, true, RESULT, LEFT);

		if (i.iPar1 == 8 && registers64)
		{
			combine(i, RESULT);
			d(i, ADDI, RESULT, RESULT, inc ? 1 : -1);
			split(i);
		}
		else if (i.iPar1 == 8)
		{
			d(i, 0x30000000, RESULT, RESULT, inc ? 1 : -1); //addic
			x(i, inc ? 0x7C000194 : 0x7C0001D4, RESULT + 1, RESULT + 1, 0); //addze/addme
		}
		else
			d(i, ADDI, RESULT, RESULT, inc ? 1 : -1);

		memory(i, i.iPar1, false, RESULT, LEFT);
	}

	private void compare(Instruction i)
	{
		read(i, LEFT, i.reg0, i.iPar1);
		read(i, RIGHT, i.reg1, i.iPar1);

		int op = i.iPar2 == Ops.C_BO ? CMPLW : CMPW;

		if (i.iPar1 == 8)
		{
			x(i, op, 0, LEFT + 1, RIGHT + 1);
			emit(i, 0x40820008); //bne done
			op = CMPLW;
		}

		x(i, op, 0, LEFT, RIGHT);
	}

	private void call(Instruction i)
	{
		if (i.type == SSADef.I_CALLind)
		{
			load(i, LEFT, i.reg0, 1);
			d(i, LWZ, LEFT, LEFT, i.iPar1);

			// Interface slots are signed offsets in the 32-bit object layout.
			x(i, ADD, LEFT, UNIT, LEFT);
			mask(i, LEFT, 32);
			d(i, LWZ, LEFT, LEFT, 0);
		}
		else
		{
			load(i, LEFT, i.reg0, 0);
			d(i, LWZ, LEFT, LEFT, i.iPar1);
		}

		address(i, LEFT, LEFT, ctx.codeStart);
		emit(i, 0x7C0903A6 | LEFT << 21); //mtctr
		emit(i, 0x4E800421); //bctrl
	}

	private void throwFrame(Instruction i)
	{
		if (i.type != SSADef.I_TFRESET)
			imageAddress(i, RESULT);

		address(i, RIGHT, FRAME, i.iPar1);

		if (i.type == SSADef.I_TFUPD2)
		{
			d(i, STW, RESULT, RIGHT, 4);
			return;
		}

		load(i, LEFT, i.reg0, 0);

		if (i.type == SSADef.I_TFRESET)
		{
			d(i, LWZ, RESULT, RIGHT, 0);
			d(i, STW, RESULT, LEFT, 0);
			return;
		}

		// ThrowFrame restores both the native stack and the Java argument stack.
		d(i, STW, STACK, FRAME, 12);
		d(i, LWZ, TEMP, LEFT, 0);
		d(i, STW, TEMP, RIGHT, 0);
		d(i, STW, RESULT, RIGHT, 4);
		d(i, STW, UNIT, RIGHT, 8);
		d(i, STW, INSTANCE, RIGHT, 12);
		d(i, STW, FRAME, RIGHT, 16);
		d(i, STW, ARGS, RIGHT, 20);
		immediate(i, TEMP, 0);
		d(i, STW, TEMP, RIGHT, 24);
		d(i, STW, RIGHT, LEFT, 0);
	}

	private void lower(Instruction i)
	{
		int type = i.iPar1;

		switch (i.type)
		{
			case I_NONE:
			case SSADef.I_MARKER:
			case SSADef.I_NFREG:
			case SSADef.I_REGRANGE:
			case SSADef.I_KILLREG:
			case SSADef.I_KILLOJMP:
			case SSADef.I_FLOWHINT:
			case SSADef.I_ALLOCREG:
			case SSADef.I_SAVE:
			case SSADef.I_REST:
			case SSADef.I_TFUPD1:
				break;

			case I_MAGC:
				if (i.inlineUnitSize != 4 || (i.size & 3) != 0)
					fatalError("PowerPC native assembly requires MAGIC.inline32 instruction words");
				break;

			case SSADef.I_ENTER:
			case SSADef.I_ENTERINL:
				enter(i);
				break;

			case SSADef.I_LEAVE:
			case SSADef.I_LEAVEINL:
				leave(i);
				break;

			case NATIVE_STACK:
				if (i.iPar2 != 0)
					d(i, ADDI, ARGS, ARGS, -i.iPar2);
				break;

			case NATIVE_PARAMETER:
				load(i, LEFT, i.reg0, 0);
				d(i, STW, LEFT, ARGS, i.iPar2);
				break;

			case NATIVE_CALL:
				nativeCall(i);
				break;

			case IMAGE_ADDRESS:
				imageAddress(i, RESULT);
				store(i, i.reg0, RESULT, 0);
				break;

			case SSADef.I_LOADnp:
				immediate(i, RESULT, 0);
				store(i, i.reg0, RESULT, 0);

				if (type == -2)
					store(i, i.reg0, RESULT, 1);
				break;

			case SSADef.I_LOADim_i:
			case SSADef.I_LOADim_p:
				immediate(i, RESULT, i.iPar2);
				store(i, i.reg0, RESULT, 0);
				break;

			case SSADef.I_LOADim_l:
				immediate(i, RESULT, (int) i.lPar);
				immediate(i, RESULT + 1, (int) (i.lPar >> 32));
				write(i, i.reg0, RESULT, type);
				break;

			case SSADef.I_LOADaddr:
				if (i.reg1 == SSADef.R_BASE && type >= 0)
					d(i, LWZ, LEFT, FRAME, 4);
				else
					load(i, LEFT, i.reg1, 0);

				address(i, RESULT, LEFT, type);
				store(i, i.reg0, RESULT, 0);
				break;

			case SSADef.I_LOADval:
				load(i, LEFT, i.reg1, 0);
				memory(i, type, true, RESULT, LEFT);
				write(i, i.reg0, RESULT, type);
				break;

			case SSADef.I_ASSIGN:
				load(i, LEFT, i.reg0, 0);
				read(i, RIGHT, i.reg1, type);
				memory(i, type, false, RIGHT, LEFT);
				break;

			case SSADef.I_COPY:
				read(i, LEFT, i.reg1, type);
				write(i, i.reg0, LEFT, type);
				break;

			case SSADef.I_CONV:
				if (floating(type) || floating(i.iPar2))
				{
					floatConvert(i);
					break;
				}

				load(i, LEFT, i.reg1, 0);

				if (type == 8)
				{
					if (i.iPar2 == 8)
						load(i, LEFT + 1, i.reg1, 1);
					else
						x(i, 0x7C000670, LEFT, LEFT + 1, 31); //srawi
				}
				else
					convert(i, LEFT, type);

				write(i, i.reg0, LEFT, type);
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
				if (floating(type))
					floatingOp(i);
				else
					binary(i);
				break;

			case SSADef.I_NEG:
			case SSADef.I_NOT:
			case SSADef.I_BINV:
				if (floating(type))
					floatingOp(i);
				else
					unary(i);
				break;

			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				if (floating(type))
					fatalError("PowerPC floating point increment is unsupported");
				else
					increment(i);
				break;

			case SSADef.I_CMP:
				if (floating(type))
					floatingOp(i);
				else
					compare(i);
				break;

			case SSADef.I_TFBUILD:
			case SSADef.I_TFUPD2:
			case SSADef.I_TFRESET:
				throwFrame(i);
				break;

			case SSADef.I_EXCEPT:
				emit(i, 0x7FE00008); //trap
				break;

			case SSADef.I_JUMP:
				emit(i, 0);
				break;

			case SSADef.I_PUSH:
			case SSADef.I_PUSHnp:
			case SSADef.I_PUSHim_i:
			case SSADef.I_PUSHim_l:
				push(i);
				break;

			case SSADef.I_POP:
				memory(i, type, true, LEFT, ARGS);
				d(i, ADDI, ARGS, ARGS, pair(type) ? 8 : 4);
				write(i, i.reg0, LEFT, type);
				break;

			case SSADef.I_CALLim_p:
				emit(i, 0x48000001);
				addToCodeRefFixupList(i, 0);
				break;

			case SSADef.I_MOVEMAP:
				store(i, i.reg0, PRIMARY, 1);
				break;

			case SSADef.I_CALLind:
			case SSADef.I_CALL:
				call(i);
				break;

			case SSADef.I_BOUND:
				load(i, LEFT, i.reg0, 0);
				load(i, RIGHT, i.reg1, 0);
				d(i, LWZ, LEFT, LEFT, type);
				x(i, CMPLW, 0, RIGHT, LEFT);
				break;

			case SSADef.I_DEREF:
				load(i, LEFT, i.reg1, 0);
				load(i, RIGHT, i.reg2, 0);
				d(i, 0x1C000000, RIGHT, RIGHT, i.iPar2); //mulli
				x(i, ADD, RESULT, LEFT, RIGHT);
				address(i, RESULT, RESULT, type);
				store(i, i.reg0, RESULT, 0);
				break;

			default:
				fatalError("PowerPC unsupported SSA instruction " + (i.type & SSADef.ICODEMASK));
		}
	}
}

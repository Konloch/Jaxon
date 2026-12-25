/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.arm;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSA;
import sjc.backend.ssa.SSADef;
import sjc.compbase.Marks;
import sjc.compbase.Modifier;
import sjc.compbase.Mthd;
import sjc.compbase.Ops;
import sjc.compbase.StdTypes;
import sjc.compbase.Unit;

/**
 * ARMv6-M Thumb backend. r0 and r12 hold the Java result, r5 and r6
 * the class and instance. r7 points to the saved frame and return address.
 *
 * @author Konloch
 * @date 12/21/2026
 */
public class Thumb extends SSA
{
	private static final int UNIT = 5, INSTANCE = 6, FRAME = 7, STACK = 13;
	private static final int INVERT_FLOAT = 0x100;
	private int[] registers = new int[64];
	private int locals, spills;
	private boolean interrupt;

	public Thumb()
	{
		super(4);

		needsAlignedVrbls = true;
		maxInstrCodeSize = 256;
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
			return (condition & INVERT_FLOAT) != 0 ? Ops.C_EQ : Ops.C_NE;
		}

		return super.genComp(left, right, type, condition);
	}

	private int branch(int distance)
	{
		// BL also gives us a long unconditional jump. LR is saved on entry.
		if ((distance & 1) != 0 || distance < -0x400000 || distance >= 0x400000)
			fatalError("Thumb branch out of range");

		return 0xF800F000 | (distance >> 12 & 0x7FF) | (distance >> 1 & 0x7FF) << 16;
	}

	@Override
	public void putCodeRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		int distance = mem.getAddrAsInt(ptr, ptrOff) - mem.getAddrAsInt(loc, offset) - 4;
		mem.putInt(loc, offset, branch(distance));
	}

	@Override
	public void finalizeInstructions(Instruction first)
	{
		if (regCnt > registers.length)
			registers = new int[regCnt * 2];

		spills = 0;
		int depth = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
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
			fatalError("Unbalanced Thumb SSA registers");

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

			int distance = i.jDest.iPar3 - i.iPar3 - i.size;
			i.replaceInt(i.size - 4, branch(distance));
		}
	}

	private void move(Instruction i, int dst, int src)
	{
		if (dst != src)
			i.putShort(0x4600 | (dst & 8) << 4 | src << 3 | (dst & 7));
	}

	private void constant(Instruction i, int dst, int value)
	{
		if (value < 0 && value >= -256)
		{
			i.putShort(0x2000 | dst << 8 | ~value);
			i.putShort(0x43C0 | dst << 3 | dst);
			return;
		}

		int shift = 24;
		while (shift > 0 && value >>> shift == 0)
			shift -= 8;

		i.putShort(0x2000 | dst << 8 | value >>> shift);
		while (shift > 0)
		{
			shift -= 8;
			i.putShort(0x0200 | dst << 3 | dst);

			int next = value >>> shift & 255;
			if (next != 0)
				i.putShort(0x3000 | dst << 8 | next);
		}
	}

	private void address(Instruction i, int dst, int base, int offset)
	{
		if (offset == 0)
			move(i, dst, base);
		else if (offset >= -255 && offset <= 255)
		{
			move(i, dst, base);
			i.putShort((offset < 0 ? 0x3800 : 0x3000) | dst << 8 | Math.abs(offset));
		}
		else
		{
			move(i, dst, base);
			constant(i, 4, offset);
			i.putShort(0x1900 | dst << 3 | dst);
		}
	}

	private int physical(int reg)
	{
		switch (reg)
		{
			case SSADef.R_PRIR:
				return 0;
			case SSADef.R_CLSS:
				return UNIT;
			case SSADef.R_INST:
				return INSTANCE;
			case SSADef.R_BASE:
				return FRAME;
			case SSADef.R_STCK:
				return STACK;
		}

		return -1;
	}

	private void load(Instruction i, int dst, int src)
	{
		int reg = physical(src);

		if (reg >= 0)
			move(i, dst, reg);
		else
		{
			address(i, 3, FRAME, registers[src] - locals);
			i.putShort(0x6818 | dst);
		}
	}

	private void store(Instruction i, int dst, int src)
	{
		int reg = physical(dst);

		if (reg >= 0)
			move(i, reg, src);
		else
		{
			address(i, 3, FRAME, registers[dst] - locals);
			i.putShort(0x6018 | src);
		}
	}

	private void enter(Instruction i)
	{
		if ((i.refMthd.marker & Marks.K_NTCB) != 0)
			fatalError("Thumb native callbacks are unsupported");

		boolean handler = (i.refMthd.marker & Marks.K_INTR) != 0;

		if (handler && (i.type == SSADef.I_ENTERINL || (i.refMthd.modifier & Modifier.M_STAT) == 0 ||
				i.refMthd.param != null || i.refMthd.retType.baseType != StdTypes.T_VOID))
			fatalError("Thumb interrupts require a static void method without arguments");

		if (i.type == SSADef.I_ENTER)
			interrupt = handler;

		locals = i.iPar1;
		// Hardware stacks r0-r3, r12, lr, pc and xPSR. Save all other registers we use.
		i.putShort(handler ? 0xB5F0 : 0xB580);
		move(i, FRAME, STACK);
		address(i, 1, FRAME, -locals - spills);
		move(i, STACK, 1);

		if (locals != 0)
		{
			address(i, 1, FRAME, -locals);
			constant(i, 2, 0);
			i.putShort(0xC104); //stmia r1!,{r2}
			i.putShort(0x42B9); //cmp r1,r7
			i.putShort(0xD1FC); //bne clear
		}
	}

	private void leave(Instruction i)
	{
		move(i, STACK, FRAME);
		i.putShort(interrupt && i.type == SSADef.I_LEAVE ? 0xBCF0 : 0xBC80);
		i.putShort(0xBC08); //pop {r3}

		if (i.iPar2 != 0)
		{
			address(i, 1, STACK, i.iPar2);
			move(i, STACK, 1);
		}

		if (i.type == SSADef.I_LEAVEINL)
			locals = i.refMthd.varSize;
		else
			i.putShort(0x4718); //bx r3
	}

	private void convert(Instruction i, int type)
	{
		if (type == 1)
			i.putShort(0xB249); //sxtb r1,r1
		else if (type == 2)
			i.putShort(0xB209); //sxth r1,r1
		else if (type == 3)
			i.putShort(0xB289); //uxth r1,r1
	}

	private void memory(Instruction i, int type)
	{
		// r1 holds the address and r2 the value.
		boolean write = i.type == SSADef.I_ASSIGN || i.type == SSADef.I_ASSIGNcmplx;
		boolean increment = i.type == SSADef.I_INCmem || i.type == SSADef.I_DECmem;
		load(i, 1, write || increment ? i.reg0 : i.reg1);

		if (write)
			load(i, 2, i.reg1);

		if (i.type == SSADef.I_LOADcmplx || i.type == SSADef.I_ASSIGNcmplx)
			address(i, 1, 1, i.iPar2);

		int code = type == 1 ? 0x700A : type == 2 || type == 3 ? 0x800A : 0x600A;

		if (!write)
			i.putShort(code | 0x800);

		if (increment)
			i.putShort(i.type == SSADef.I_INCmem ? 0x3201 : 0x3A01);

		if (write || increment)
			i.putShort(code);
		else
		{
			move(i, 1, 2);
			convert(i, type);
			store(i, i.reg0, 1);
		}
	}

	private int inverse(int condition)
	{
		switch (condition)
		{
			case SSADef.CC_LW:
				return 10;
			case SSADef.CC_GE:
				return 11;
			case SSADef.CC_GT:
				return 13;
			case SSADef.CC_LE:
				return 12;
			case SSADef.CC_EQ:
				return 1;
			case SSADef.CC_NE:
				return 0;
			case SSADef.CC_BO:
				return 2;
		}

		fatalError("Unsupported Thumb branch");
		return 0;
	}

	private void divide(Instruction i)
	{
		// Unsigned restoring division with the result sign saved in r4.
		move(i, 4, 1);

		if (i.type == SSADef.I_DIV)
			i.putShort(0x4054); //eors r4,r2

		i.putShort(0x2900); //cmp r1,#0
		i.putShort(0xD500); //bpl
		i.putShort(0x4249); //negs r1,r1
		i.putShort(0x2A00); //cmp r2,#0
		i.putShort(0xD100); //bne
		i.putShort(0xDE00); //udf
		i.putShort(0xD500); //bpl
		i.putShort(0x4252); //negs r2,r2
		i.putShort(0xB401); //push {r0}
		i.putShort(0x2020); //movs r0,#32
		i.putShort(0x2300); //movs r3,#0
		i.putShort(0x0049); //lsls r1,r1,#1
		i.putShort(0x415B); //adcs r3,r3
		i.putShort(0x4293); //cmp r3,r2
		i.putShort(0xD301); //blo
		i.putShort(0x1A9B); //subs r3,r3,r2
		i.putShort(0x3101); //adds r1,#1
		i.putShort(0x3801); //subs r0,#1
		i.putShort(0xD1F7); //bne loop
		i.putShort(0xBC01); //pop {r0}

		if (i.type == SSADef.I_MOD)
			move(i, 1, 3);

		i.putShort(0x2C00); //cmp r4,#0
		i.putShort(0xD500); //bpl
		i.putShort(0x4249); //negs r1,r1
	}

	private void arithmetic(Instruction i)
	{
		load(i, 1, i.reg1);

		if (i.type == SSADef.I_BINV)
			constant(i, 2, 1);
		else if (i.type != SSADef.I_NEG && i.type != SSADef.I_NOT)
			load(i, 2, i.reg2);

		if (i.type == SSADef.I_SHL || i.type == SSADef.I_SHRA || i.type == SSADef.I_SHRL)
		{
			constant(i, 3, 31);
			i.putShort(0x401A); //ands r2,r3
		}

		switch (i.type)
		{
			case SSADef.I_ADD:
				i.putShort(0x1889);
				break;
			case SSADef.I_SUB:
				i.putShort(0x1A89);
				break;
			case SSADef.I_MUL:
				i.putShort(0x4351);
				break;
			case SSADef.I_DIV:
			case SSADef.I_MOD:
				divide(i);
				break;
			case SSADef.I_AND:
				i.putShort(0x4011);
				break;
			case SSADef.I_OR:
				i.putShort(0x4311);
				break;
			case SSADef.I_BINV:
			case SSADef.I_XOR:
				i.putShort(0x4051);
				break;
			case SSADef.I_SHL:
				i.putShort(0x4091);
				break;
			case SSADef.I_SHRA:
				i.putShort(0x4111);
				break;
			case SSADef.I_SHRL:
				i.putShort(0x40D1);
				break;
			case SSADef.I_NEG:
				i.putShort(0x4249);
				break;
			case SSADef.I_NOT:
				i.putShort(0x43C9);
				break;
		}

		convert(i, i.iPar1);
		store(i, i.reg0, 1);
	}

	private boolean floating(int type)
	{
		return type == 5 || type == 9;
	}

	private boolean wide(int type)
	{
		return type == 8 || type == 9;
	}

	private void loadPair(Instruction i, int src)
	{
		if (src == SSADef.R_PRIR)
		{
			move(i, 1, 0);
			move(i, 2, 12);
			return;
		}

		address(i, 3, FRAME, registers[src] - locals);
		i.putShort(0xCB06); //ldmia r3!,{r1,r2}
	}

	private void storePair(Instruction i, int dst)
	{
		if (dst == SSADef.R_PRIR)
		{
			move(i, 0, 1);
			move(i, 12, 2);
			return;
		}

		address(i, 3, FRAME, registers[dst] - locals);
		i.putShort(0xC306); //stmia r3!,{r1,r2}
	}

	private void argument(Instruction i, int src, int type)
	{
		if (wide(type))
			loadPair(i, src);
		else
		{
			load(i, 1, src);

			if (type == 5)
				constant(i, 2, 0);
			else
				i.putShort(0x17CA); //asrs r2,r1,#31
		}

		i.putShort(0xB406);
	}

	private void numeric(Instruction i, int type, int op)
	{
		Unit numbers = ctx.rte.searchUnit("Numbers");
		Mthd target = numbers == null ? null : numbers.mthds;
		while (target != null && !target.name.equals("calculate"))
			target = target.nextMthd;

		if (target == null || target.parSize != 20 || (target.marker & Marks.K_FCDG) == 0)
		{
			fatalError("Thumb arithmetic requires rte.Numbers.calculate(long, long, int)");
			return;
		}

		if (i.type == SSADef.I_CONV)
		{
			argument(i, i.reg1, type);
			i.putShort(0xB082); //unused right operand
		}
		else
		{
			argument(i, i.type == SSADef.I_CMP ? i.reg0 : i.reg1, type);
			argument(i, i.type == SSADef.I_CMP ? i.reg1 : i.reg2, type);
		}

		// High byte holds the SSA source type. The low byte selects the
		// destination type, the comparison condition or the arithmetic operator.
		constant(i, 1, type << 8 | op);
		i.putShort(0xB402);
		i.refMthd = target;
		addToCodeRefFixupList(i, i.size);
		i.putInt(0);

		if (i.type == SSADef.I_CMP)
		{
			i.putShort(0x2800); //cmp r0,#0
			return;
		}

		move(i, 1, 0);

		if (wide(i.iPar1))
		{
			move(i, 2, 12);
			storePair(i, i.reg0);
		}
		else
		{
			convert(i, i.iPar1);
			store(i, i.reg0, 1);
		}
	}

	private boolean realOperation(Instruction i)
	{
		switch (i.type)
		{
			case SSADef.I_NEG:
				if (i.iPar1 == 5)
					load(i, 1, i.reg1);
				else
					loadPair(i, i.reg1);

				constant(i, 3, 0x80000000);

				if (i.iPar1 == 5)
				{
					i.putShort(0x4059);
					store(i, i.reg0, 1);
				}
				else
				{
					i.putShort(0x405A);
					storePair(i, i.reg0);
				}
				break;
			case SSADef.I_ADD:
				numeric(i, i.iPar1, '+');
				break;
			case SSADef.I_SUB:
				numeric(i, i.iPar1, '-');
				break;
			case SSADef.I_MUL:
				numeric(i, i.iPar1, '*');
				break;
			case SSADef.I_DIV:
				numeric(i, i.iPar1, '/');
				break;
			case SSADef.I_MOD:
				numeric(i, i.iPar1, '%');
				break;
			case SSADef.I_CMP:
				numeric(i, i.iPar1, i.iPar2);
				break;
			default:
				return false;
		}

		return true;
	}

	private void shiftPair(Instruction i)
	{
		loadPair(i, i.reg1);
		load(i, 4, i.reg2);
		constant(i, 3, 63);
		i.putShort(0x4023); //ands r3,r4
		i.putShort(i.type == SSADef.I_SHL ? 0xD003 : 0xD005);

		if (i.type == SSADef.I_SHL)
		{
			i.putShort(0x0049); //lsls r1,r1,#1
			i.putShort(0x4152); //adcs r2,r2
		}
		else
		{
			i.putShort(0x07D4); //lsls r4,r2,#31
			i.putShort(0x0849); //lsrs r1,r1,#1
			i.putShort(0x4321); //orrs r1,r4
			i.putShort(i.type == SSADef.I_SHRA ? 0x1052 : 0x0852);
		}

		i.putShort(0x3B01); //subs r3,#1
		i.putShort(i.type == SSADef.I_SHL ? 0xD1FB : 0xD1F9);
		storePair(i, i.reg0);
	}

	private void pairMemory(Instruction i)
	{
		boolean write = i.type == SSADef.I_ASSIGN || i.type == SSADef.I_ASSIGNcmplx;
		boolean increment = i.type == SSADef.I_INCmem || i.type == SSADef.I_DECmem;

		if (write)
			loadPair(i, i.reg1);

		load(i, 4, write || increment ? i.reg0 : i.reg1);

		if (i.type == SSADef.I_LOADcmplx || i.type == SSADef.I_ASSIGNcmplx)
		{
			move(i, 3, 4);
			address(i, 3, 3, i.iPar2);
			move(i, 4, 3);
		}

		if (!write)
		{
			i.putShort(0x6821);
			i.putShort(0x6862);
		}

		if (increment)
		{
			constant(i, 3, 0);
			i.putShort(i.type == SSADef.I_INCmem ? 0x3101 : 0x3901);
			i.putShort(i.type == SSADef.I_INCmem ? 0x415A : 0x419A);
		}

		if (write || increment)
			i.putShort(0xC406);
		else
			storePair(i, i.reg0);
	}

	private void pair(Instruction i)
	{
		if (i.iPar1 == 9 && realOperation(i))
			return;

		switch (i.type)
		{
			case SSADef.I_SAVE:
			case SSADef.I_REST:
			case SSADef.I_ALLOCREG:
				return;
			case SSADef.I_LOADim_l:
			case SSADef.I_PUSHim_l:
				constant(i, 1, (int) i.lPar);
				constant(i, 2, (int) (i.lPar >>> 32));

				if (i.type == SSADef.I_PUSHim_l)
				{
					i.putShort(0xB406);
					return;
				}
				break;
			case SSADef.I_PUSH:
				argument(i, i.reg0, i.iPar1);
				return;
			case SSADef.I_POP:
				i.putShort(0xBC06);
				break;
			case SSADef.I_COPY:
				loadPair(i, i.reg1);
				break;
			case SSADef.I_CONV:
				if (i.iPar1 != 8)
				{
					loadPair(i, i.reg1);
					convert(i, i.iPar1);
					store(i, i.reg0, 1);
					return;
				}

				load(i, 1, i.reg1);
				i.putShort(i.iPar2 == -1 ? 0x2200 : 0x17CA);
				break;
			case SSADef.I_LOADval:
			case SSADef.I_LOADcmplx:
			case SSADef.I_ASSIGN:
			case SSADef.I_ASSIGNcmplx:
			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				pairMemory(i);
				return;
			case SSADef.I_SHL:
			case SSADef.I_SHRL:
			case SSADef.I_SHRA:
				shiftPair(i);
				return;
			case SSADef.I_NEG:
				loadPair(i, i.reg1);
				constant(i, 3, 0);
				i.putShort(0x4249); //negs r1,r1
				i.putShort(0x4193); //sbcs r3,r2
				move(i, 2, 3);
				break;
			case SSADef.I_NOT:
				loadPair(i, i.reg1);
				i.putShort(0x43C9);
				i.putShort(0x43D2);
				break;
			case SSADef.I_MUL:
			case SSADef.I_DIV:
			case SSADef.I_MOD:
				realOperation(i);
				return;
			default:
				binaryPair(i);
				return;
		}

		storePair(i, i.reg0);
	}

	private void binaryPair(Instruction i)
	{
		loadPair(i, i.type == SSADef.I_CMP ? i.reg0 : i.reg1);
		i.putShort(0xB406);
		loadPair(i, i.type == SSADef.I_CMP ? i.reg1 : i.reg2);
		move(i, 3, 1);
		move(i, 4, 2);
		i.putShort(0xBC06);

		switch (i.type)
		{
			case SSADef.I_CMP:
				// Compare high words as signed, then bias the unsigned low words.
				i.putShort(0x42A2); //cmp r2,r4
				i.putShort(0xD104);
				i.putShort(0x2201);
				i.putShort(0x07D2);
				i.putShort(0x4051);
				i.putShort(0x4053);
				i.putShort(0x4299);
				return;
			case SSADef.I_ADD:
				i.putShort(0x18C9);
				i.putShort(0x4162);
				break;
			case SSADef.I_SUB:
				i.putShort(0x1AC9);
				i.putShort(0x41A2);
				break;
			case SSADef.I_AND:
				i.putShort(0x4019);
				i.putShort(0x4022);
				break;
			case SSADef.I_OR:
				i.putShort(0x4319);
				i.putShort(0x4322);
				break;
			case SSADef.I_XOR:
				i.putShort(0x4059);
				i.putShort(0x4062);
				break;
			default:
				fatalError("Unsupported Thumb pair operation " + (i.type & SSADef.ICODEMASK));
				return;
		}

		storePair(i, i.reg0);
	}

	private void lower(Instruction i)
	{
		int type = i.iPar1;

		if (i.type > 0 && (i.type & SSADef.IP_size) != 0 && type == -2)
		{
			fatalError("Thumb interface dispatch is unsupported");
			return;
		}

		if (i.type == SSADef.I_CONV && (floating(type) || floating(i.iPar2)))
		{
			numeric(i, i.iPar2, type);
			return;
		}

		if (i.type == SSADef.I_LOADim_l || i.type == SSADef.I_PUSHim_l ||
				i.type == SSADef.I_CONV && i.iPar2 == 8 ||
				i.type > 0 && (i.type & SSADef.IP_size) != 0 && wide(type))
		{
			pair(i);
			return;
		}

		if (type == 5 && realOperation(i))
			return;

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
			case SSADef.I_ALLOCREG:
				break;
			case I_MAGC:
				if (i.inlineUnitSize != 2 || (i.size & 1) != 0)
					fatalError("Thumb requires MAGIC.inline16 instructions");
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
				constant(i, 1, i.type == SSADef.I_LOADim_p ? type : i.iPar2);
				store(i, i.reg0, 1);
				break;
			case SSADef.I_LOADaddr:
				load(i, 1, i.reg1);
				address(i, 1, 1, i.reg1 == SSADef.R_BASE && type >= 0 ? type + 8 : type);
				store(i, i.reg0, 1);
				break;
			case SSADef.I_LOADval:
			case SSADef.I_LOADcmplx:
			case SSADef.I_ASSIGN:
			case SSADef.I_ASSIGNcmplx:
			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				memory(i, type);
				break;
			case SSADef.I_COPY:
			case SSADef.I_CONV:
				load(i, 1, i.reg1);
				convert(i, type);
				store(i, i.reg0, 1);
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
				arithmetic(i);
				break;
			case SSADef.I_CMP:
				load(i, 1, i.reg0);
				load(i, 2, i.reg1);
				i.putShort(0x4291); //cmp r1,r2
				break;
			case SSADef.I_JUMP:
				if (type != SSADef.CC_AL)
					i.putShort(0xD001 | inverse(type) << 8);

				i.putInt(0);
				break;
			case SSADef.I_PUSH:
				load(i, 1, i.reg0);
				i.putShort(0xB402);
				break;
			case SSADef.I_PUSHnp:
			case SSADef.I_PUSHim_i:
				constant(i, 1, i.iPar2);
				i.putShort(0xB402);
				break;
			case SSADef.I_POP:
				i.putShort(0xBC02);
				store(i, i.reg0, 1);
				break;
			case SSADef.I_CALLim_p:
				i.putInt(0);
				addToCodeRefFixupList(i, 0);
				break;
			case SSADef.I_CALL:
				load(i, 1, i.reg0);
				address(i, 1, 1, type);
				i.putShort(0x6809);
				address(i, 1, 1, ctx.codeStart + 1);
				i.putShort(0x4788); //blx r1
				break;
			case SSADef.I_BOUND:
				load(i, 1, i.reg0);
				load(i, 2, i.reg1);
				address(i, 1, 1, type);
				i.putShort(0x6809);
				i.putShort(0x428A); //cmp r2,r1
				break;
			case SSADef.I_DEREF:
				load(i, 1, i.reg1);
				load(i, 2, i.reg2);
				constant(i, 3, i.iPar2);
				i.putShort(0x435A); //muls r2,r3
				i.putShort(0x1889); //adds r1,r1,r2
				address(i, 1, 1, type);
				store(i, i.reg0, 1);
				break;
			case SSADef.I_EXCEPT:
				i.putShort(0xDE00);
				break;
			default:
				fatalError("Unsupported Thumb SSA instruction " + (i.type & SSADef.ICODEMASK));
		}
	}
}

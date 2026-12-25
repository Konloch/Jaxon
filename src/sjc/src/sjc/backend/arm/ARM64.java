/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.arm;

import sjc.backend.ImageReferences;
import sjc.backend.Instruction;
import sjc.backend.ssa.SSA;
import sjc.backend.ssa.SSADef;
import sjc.compbase.AccVar;
import sjc.compbase.Marks;
import sjc.compbase.Mthd;
import sjc.compbase.Ops;
import sjc.compbase.Param;
import sjc.compbase.StdTypes;
import sjc.compbase.TypeRef;
import sjc.osio.TextPrinter;
import sjc.output.ARM64Object;
import sjc.output.ELFLibrary;
import sjc.output.SharedLibrary;
import sjc.output.WinDLL;

/**
 * Native AArch64 lowering for SJC's integer SSA instructions.
 * x0 carries the Java result, x19 and x20 the class and instance.
 * The launcher owns x21. Each Java argument occupies a 16-byte stack slot.
 *
 * @author Konloch
 * @date 12/10/2026
 */
public class ARM64 extends SSA implements ImageReferences
{
	private static final int IMAGE_ADDRESS = -2;
	private static final int NULL_INTERFACE_ARG = -3;
	private static final int SAVE_CONTEXT = -4, RESTORE_CONTEXT = -5;
	private static final int CALL_INT_CALLBACK = -6;
	private static final int NATIVE_STACK = -7, NATIVE_PARAMETER = -8, NATIVE_CALL = -9;
	private static final int LIBRARY_ADDRESS = -10;
	private static final int CALL_CALLBACK = -21;
	private static final int LIBRARY_BARRIER = -22;
	private static final int INVERT_FLOAT = 0x100;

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

	private static final int FRAME = 29, STACK = 31, ADDRESS = 14;
	private static final int LEFT = 9, RIGHT = 10, RESULT = 11;
	private int[] references = new int[64];
	private int referenceCount;
	private int[] methodData = new int[64];
	private int dataCount, methodEnd;
	private int[] registers = new int[64];
	private int locals, spills, executionBias;
	private Mthd method;

	@Override
	public void fatalError(String message)
	{
		if (method != null)
		{
			if (method.owner.name == null || method.name == null || message == null)
				throw new NullPointerException("Missing arm64 diagnostic text");

			message = method.owner.name + "." + method.name + ": " + message;
		}

		super.fatalError(message);
	}

	public int getMethodExecutionBias()
	{
		return executionBias;
	}

	@Override
	public boolean setParameter(String option, TextPrinter out)
	{
		if (option == null || !option.equals("macho") && !option.equals("android"))
			return super.setParameter(option, out);

		executionBias = 0x02000000;
		return true;
	}

	@Override
	public void genPushConstVal(int val, int type)
	{
		if (type != StdTypes.T_DPTR || val != 0)
		{
			super.genPushConstVal(val, type);
			return;
		}

		instruction(NULL_INTERFACE_ARG);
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
	public void genReserveNativeStack(int size)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_STACK;
		i.iPar2 = (size + 15) & ~15;
		appendInstruction(i);
	}

	@Override
	public void genStoreNativeParameter(int offset, int src, int type)
	{
		if (type == StdTypes.T_DPTR || !(ctx.imgOut instanceof SharedLibrary) && (type == StdTypes.T_FLT || type == StdTypes.T_DBL))
			fatalError("arm64 native calls require integer or pointer arguments");

		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_PARAMETER;
		i.reg0 = src;
		i.iPar2 = offset;
		appendInstruction(i);
	}

	@Override
	public void genCallNative(Object loc, int off, boolean relative, int parSize, int resultType)
	{
		if (relative || resultType == StdTypes.T_FLT || resultType == StdTypes.T_DBL)
			fatalError("arm64 native calls require static addresses and integer or pointer results");

		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_CALL;
		i.iPar1 = resultType;
		i.lPar = mem.getAddrAsLong(loc, off);
		i.iPar2 = parSize;
		appendInstruction(i);
	}

	@Override
	public void genCallIntCallback(boolean windows)
	{
		instruction(CALL_INT_CALLBACK);
	}

	@Override
	public void genCallCallback(Mthd dest, int resultType)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = CALL_CALLBACK;
		i.refMthd = dest;
		i.iPar1 = resultType;
		i.iPar2 = (dest.parSize + 15) & ~15;
		appendInstruction(i);
	}

	@Override
	public void genCallImport(Mthd dest, int resultType)
	{
		if (dest.parSize > 128)
		{
			fatalError("arm64 library imports support at most 16 arguments");
			return;
		}

		genLinkCall(dest);
	}

	public void genLinkCall(Mthd target)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_CALL;
		i.iPar1 = target.retType.baseType;
		i.iPar2 = target.parSize;
		i.refMthd = target;
		appendInstruction(i);
	}

	public void libraryBarrier()
	{
		instruction(LIBRARY_BARRIER);
	}

	private void instruction(int type)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = type;
		appendInstruction(i);
	}

	public ARM64()
	{
		super(8);

		needsAlignedVrbls = true;
		maxInstrCodeSize = 128;
	}

	@Override
	public void putRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		mem.putLong(loc, offset, mem.getAddrAsLong(ptr, ptrOff));

		if (loc != null)
		{
			int address = mem.getAddrAsInt(loc, offset);
			int low = 0, high = referenceCount;

			while (low < high)
			{
				int mid = (low + high) >>> 1;
				if (references[mid] < address)
					low = mid + 1;
				else
					high = mid;
			}

			if (low < referenceCount && references[low] == address)
			{
				if (ptr == null)
				{
					referenceCount--;
					for (int i = low; i < referenceCount; i++)
						references[i] = references[i + 1];
				}
			}
			else if (ptr != null)
			{
				if (referenceCount == references.length)
				{
					int[] grown = new int[referenceCount * 2];
					for (int i = 0; i < referenceCount; i++)
						grown[i] = references[i];
					references = grown;
				}

				for (int i = referenceCount; i > low; i--)
					references[i] = references[i - 1];

				references[low] = address;
				referenceCount++;
			}
		}
	}

	@Override
	public int[] getImageReferenceAddresses()
	{
		int[] result = new int[referenceCount];
		for (int i = 0; i < referenceCount; i++)
			result[i] = references[i];

		return result;
	}

	@Override
	public int[] getMethodDataAddresses()
	{
		collectMethodData(mem.getBaseAddress() + mem.getCurrentAllocAmountHint());

		int[] result = new int[dataCount];
		for (int i = 0; i < dataCount; i++)
			result[i] = methodData[i];

		return result;
	}

	private void collectMethodData(int end)
	{
		if (methodEnd == 0)
			methodEnd = mem.getBaseAddress() + ctx.codeImageOffset;

		while (methodEnd < end)
		{
			if (dataCount == methodData.length)
			{
				int[] grown = new int[dataCount * 2];
				for (int i = 0; i < dataCount; i++)
					grown[i] = methodData[i];

				methodData = grown;
			}

			methodData[dataCount++] = methodEnd;
			methodEnd += 8;
		}
	}

	@Override
	public void putCodeRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		long distance = mem.getAddrAsLong(ptr, ptrOff) - mem.getAddrAsLong(loc, offset);
		if (!fitsBranch(distance, 26))
			fatalError("arm64 direct call exceeds BL range or has an unaligned destination");
		else
			mem.putInt(loc, offset, 0x94000000 | ((int) (distance >> 2) & 0x03FFFFFF));
	}

	@Override
	public void genLoadVarAddr(int dst, int src, Object loc, int off)
	{
		if (src != 0 || loc == null)
		{
			super.genLoadVarAddr(dst, src, loc, off);
			return;
		}

		if (loc instanceof AccVar && ctx.imgOut instanceof SharedLibrary)
		{
			Instruction i = getUnlinkedInstruction();
			i.type = LIBRARY_ADDRESS;
			i.reg0 = dst;
			i.iPar2 = ((SharedLibrary) ctx.imgOut).field((AccVar) loc);
			appendInstruction(i);
			return;
		}

		imageAddress(dst, loc, off);
	}

	@Override
	public void genLoadConstUnitContext(int dst, Object loc)
	{
		imageAddress(dst, loc, 0);
	}

	private void imageAddress(int dst, Object loc, int off)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = IMAGE_ADDRESS;
		i.reg0 = dst;
		i.lPar = mem.getAddrAsLong(loc, off);
		appendInstruction(i);
	}

	@Override
	public void finalizeInstructionAddresses(Mthd method, Instruction first, Object loc, int offset)
	{
		if (ctx.imgOut instanceof ARM64Object)
		{
			ARM64Object object = (ARM64Object) ctx.imgOut;
			object.method(this, mem.getAddrAsInt(loc, offset), method.codeSize);

			for (Instruction i = first; i != null; i = i.next)
			{
				if (i.type == IMAGE_ADDRESS)
				{
					int dst = destination(i.reg0);
					i.replaceInt(0, 0x90000000 | dst);
					i.replaceInt(4, 0x91000000 | dst << 5 | dst);
					object.address(mem.getAddrAsInt(loc, offset), (int) i.lPar);
				}
				else if (i.type == NATIVE_CALL && i.refMthd != null)
					object.call(mem.getAddrAsInt(loc, offset + (int) i.lPar), i.refMthd.linkSymbol);

				offset += i.size;
			}

			return;
		}

		if (ctx.imgOut instanceof SharedLibrary)
		{
			SharedLibrary library = (SharedLibrary) ctx.imgOut;

			for (Instruction i = first; i != null; i = i.next)
			{
				if (i.type == SSADef.I_CALLim_p && i.refMthd != null)
					library.call(method, i.refMthd, i.iPar3);
				else if (i.type == NATIVE_CALL && i.refMthd != null)
					library.call(method, i.refMthd, i.iPar3 + (int) i.lPar);
				else if (i.type == LIBRARY_ADDRESS)
					library.access(method, i.iPar2, i.iPar3, i.iPar3);
				else if (i.type == IMAGE_ADDRESS || i.type == I_MAGC || i.type == SSADef.I_LOADim_p ||
						i.type == SSADef.I_CALL || i.type == SSADef.I_CALLind || i.type == SSADef.I_TFBUILD)
					library.requiresRuntime(method);
			}
		}

		if (executionBias != 0)
		{
			int start = mem.getAddrAsInt(loc, offset);
			collectMethodData(start);
			methodEnd = (start + method.codeSize + 7) & ~7;
		}

		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == IMAGE_ADDRESS || i.type == NATIVE_CALL && i.refMthd == null && executionBias != 0)
			{
				int dst = i.type == IMAGE_ADDRESS ? destination(i.reg0) : LEFT;
				long pc = mem.getAddrAsLong(loc, offset) + executionBias;
				long pages = (i.lPar >> 12) - (pc >> 12);
				if (pages < -(1L << 20) || pages >= (1L << 20))
					fatalError("arm64 image address outside ADRP range");

				i.replaceInt(0, 0x90000000 | ((int) pages & 3) << 29
						| ((int) (pages >> 2) & 0x7FFFF) << 5 | dst);
				i.replaceInt(4, 0x91000000 | ((int) i.lPar & 4095) << 10 | dst << 5 | dst);
			}

			offset += i.size;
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
			if (i.type == SSADef.I_TFBUILD || i.type == SSADef.I_TFUPD2)
			{
				int distance = i.jDest.iPar3 - i.iPar3;
				if (distance < -0x100000 || distance >= 0x100000)
					fatalError("arm64 catch handler out of ADR range");
				i.replaceInt(0, 0x10000000 | (distance & 3) << 29 | (distance >> 2 & 0x7FFFF) << 5 | RESULT);
			}

			if (i.type != SSADef.I_JUMP)
				continue;

			int distance = i.jDest.iPar3 - i.iPar3;

			if (i.iPar1 == SSADef.CC_AL && fitsBranch(distance, 26))
				i.replaceInt(0, 0x14000000 | (distance >> 2 & 0x03FFFFFF));
			else if (i.iPar1 != SSADef.CC_AL && fitsBranch(distance, 19))
				i.replaceInt(0, 0x54000000 | (distance >> 2 & 0x7FFFF) << 5 | condition(i.iPar1));
			else
				fatalError("arm64 branch out of range");
		}
	}

	private void allocateRegisters(Instruction first)
	{
		if (regCnt > registers.length)
			registers = new int[regCnt * 2];

		boolean assembly = false;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == I_MAGC)
				assembly = true;

			if (i.jDest != null)
				i.jDest.isDest = true;
		}

		//SSA releases registers in reverse allocation order. Reuse x2-x8 by
		//depth, keeping pairs and values that span a call in the stack frame.
		spills = 0;
		int depth = 0, lastCall = 0;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_ALLOCREG)
			{
				registers[i.reg0] = i.iPar1 == -2 ? 0 : i.instrNr;
				depth++;
			}
			else if (i.type == SSADef.I_KILLREG)
			{
				depth--;

				if (!assembly && depth < 7 && registers[i.reg0] > lastCall)
					registers[i.reg0] = depth + 2;
				else
				{
					int size = 16 * (depth + 1);
					registers[i.reg0] = -size;

					if (size > spills)
						spills = size;
				}
			}
			else if (i.type == SSADef.I_CALL || i.type == SSADef.I_CALLind || i.type == SSADef.I_CALLim_p ||
					i.type == CALL_INT_CALLBACK || i.type == CALL_CALLBACK || i.type == NATIVE_CALL)
				lastCall = i.instrNr;
			else if (i.type == SSADef.I_MOVEMAP)
				registers[i.reg0] = 0;
			else if (i.type == SSADef.I_LOADaddr)
				foldAddress(i);
		}

		if (depth != 0)
			fatalError("arm64 unbalanced SSA registers");
	}

	private void foldAddress(Instruction i)
	{
		Instruction next = i.next;

		if (next == null || next.isDest || next.iPar1 == -2 || next.next == null ||
				next.next.type != SSADef.I_KILLREG || next.next.reg0 != i.reg0)
			return;

		if (next.type == SSADef.I_LOADval && next.reg1 == i.reg0)
		{
			next.type = SSADef.I_LOADcmplx;
			next.reg1 = i.reg1;
		}
		else if (next.type == SSADef.I_ASSIGN && next.reg0 == i.reg0 && next.reg1 != i.reg0)
		{
			next.type = SSADef.I_ASSIGNcmplx;
			next.reg0 = i.reg1;
		}
		else
			return;

		next.iPar2 = i.reg1 == SSADef.R_BASE && i.iPar1 >= 0 ? 16 + 2 * i.iPar1 : i.iPar1;
		i.type = I_NONE;
	}

	private boolean fitsBranch(long distance, int bits)
	{
		long limit = 1L << (bits + 1);
		return (distance & 3) == 0 && distance >= -limit && distance < limit;
	}

	private int condition(int condition)
	{
		switch (condition)
		{
			case SSADef.CC_EQ:
				return 0;
			case SSADef.CC_NE:
				return 1;
			case SSADef.CC_BO:
				return 3;
			case SSADef.CC_GE:
				return 10;
			case SSADef.CC_LW:
				return 11;
			case SSADef.CC_GT:
				return 12;
			case SSADef.CC_LE:
				return 13;
		}

		fatalError("arm64 invalid branch condition");
		return 0;
	}

	private void immediate(Instruction i, int dst, long value)
	{
		if (value >= 0 && value <= 65535)
		{
			i.putInt(0xD2800000 | (int) value << 5 | dst);
			return;
		}

		if (value < 0 && value >= -65536)
		{
			i.putInt(0x92800000 | (~(int) value & 65535) << 5 | dst);
			return;
		}

		int balance = 0;
		for (int n = 0; n < 4; n++)
		{
			int part = (int) (value >>> (n * 16)) & 65535;

			if (part == 65535)
				balance++;
			else if (part == 0)
				balance--;
		}

		int fill = balance > 0 ? 65535 : 0;
		int op = balance > 0 ? 0x92800000 : 0xD2800000;
		for (int n = 0; n < 4; n++)
		{
			int part = (int) (value >>> (n * 16)) & 65535;

			if (part == fill)
				continue;

			if (op == 0x92800000)
				part ^= 65535;

			i.putInt(op | n << 21 | part << 5 | dst);
			op = 0xF2800000;
		}
	}

	private void address(Instruction i, int dst, int base, int off)
	{
		if (dst == base && off == 0)
			return;

		int op = off < 0 ? 0xD1000000 : 0x91000000;
		int value = off < 0 ? -off : off;
		if (value < 0 || value > 0xFFFFFF)
		{
			fatalError("arm64 frame or field displacement too large");
			return;
		}

		if (value >= 4096)
		{
			i.putInt(op | 1 << 22 | (value >>> 12) << 10 | base << 5 | dst);
			base = dst;
		}

		i.putInt(op | (value & 4095) << 10 | base << 5 | dst);
	}

	private int hardware(int reg)
	{
		if (reg >= SSADef.R_GPRS)
			return registers[reg];

		switch (reg)
		{
			case SSADef.R_PRIR:
				return 0;
			case SSADef.R_CLSS:
				return 19;
			case SSADef.R_INST:
				return 20;
			case SSADef.R_BASE:
				return FRAME;
			case SSADef.R_STCK:
				return STACK;
		}

		fatalError("arm64 invalid special SSA register");
		return 0;
	}

	private int source(Instruction i, int reg, int temp)
	{
		int cpu = hardware(reg);

		if (cpu >= 0 && cpu != STACK)
			return cpu;

		load(i, temp, reg);
		return temp;
	}

	private int destination(int reg)
	{
		int cpu = hardware(reg);
		return cpu < 0 || cpu == STACK ? RESULT : cpu;
	}

	private void load(Instruction i, int dst, int reg)
	{
		int cpu = hardware(reg);

		if (cpu < 0)
			memory(i, 8, true, dst, FRAME, cpu - locals);
		else
			address(i, dst, cpu, 0);
	}

	private void store(Instruction i, int reg, int src)
	{
		int cpu = hardware(reg);

		if (cpu < 0)
			memory(i, 8, false, src, FRAME, cpu - locals);
		else
			address(i, cpu, src, 0);
	}

	private void mapRegister(Instruction i, int reg, int cpu, boolean read)
	{
		if (reg == SSADef.R_PRIR)
		{
			address(i, read ? cpu : 1, read ? 1 : cpu, 0);
			return;
		}

		if (reg < SSADef.R_GPRS || registers[reg] >= 0)
		{
			fatalError("arm64 interface map requires a register pair");
			return;
		}

		memory(i, 8, read, cpu, FRAME, registers[reg] - locals + 8);
	}

	private void lowerInterface(Instruction i)
	{
		switch (i.type)
		{
			case SSADef.I_ALLOCREG:
				break;

			case SSADef.I_LOADnp:
				immediate(i, RESULT, 0);
				store(i, i.reg0, RESULT);
				mapRegister(i, i.reg0, RESULT, false);
				break;

			case SSADef.I_COPY:
				load(i, LEFT, i.reg1);
				mapRegister(i, i.reg1, RIGHT, true);
				store(i, i.reg0, LEFT);
				mapRegister(i, i.reg0, RIGHT, false);
				break;

			case SSADef.I_LOADval:
				load(i, LEFT, i.reg1);
				i.putInt(0xA9400000 | RIGHT << 10 | LEFT << 5 | RESULT);
				store(i, i.reg0, RESULT);
				mapRegister(i, i.reg0, RIGHT, false);
				break;

			case SSADef.I_ASSIGN:
				load(i, LEFT, i.reg0);
				load(i, RIGHT, i.reg1);
				mapRegister(i, i.reg1, RESULT, true);
				i.putInt(0xA9000000 | RESULT << 10 | LEFT << 5 | RIGHT);
				break;

			case SSADef.I_PUSH:
				load(i, LEFT, i.reg0);
				mapRegister(i, i.reg0, RIGHT, true);
				i.putInt(0xA9BE0000 | RIGHT << 10 | STACK << 5 | LEFT);
				break;

			case SSADef.I_POP:
				i.putInt(0xA8C20000 | RIGHT << 10 | STACK << 5 | LEFT);
				store(i, i.reg0, LEFT);
				mapRegister(i, i.reg0, RIGHT, false);
				break;

			default:
				fatalError("arm64 unsupported interface operation " + i.type);
		}
	}

	private void enter(Instruction i)
	{
		method = i.refMthd;
		if ((i.refMthd.marker & (Marks.K_INTR | Marks.K_NTCB)) != 0)
		{
			fatalError("arm64 interrupt and native callback entry conventions are unsupported");
			return;
		}

		locals = i.iPar1;
		int frame = (locals + spills + 15) & ~15;

		i.putInt(0xA9BF7BFD); //stp x29,x30,[sp,#-16]!
		address(i, FRAME, STACK, 0);
		if (frame != 0)
			address(i, STACK, STACK, -frame);

		if (locals != 0)
		{
			address(i, LEFT, FRAME, -locals);
			i.putInt(0xF800841F | LEFT << 5); //str xzr,[x9],#8
			i.putInt(0xEB00001F | FRAME << 16 | LEFT << 5);
			i.putInt(0x54FFFFC1); //b.ne -8
		}
	}

	private void leave(Instruction i)
	{
		address(i, STACK, FRAME, 0);
		i.putInt(0xA8C17BFD); //ldp x29,x30,[sp],#16

		if (i.iPar2 != 0)
			address(i, STACK, STACK, i.iPar2 * 2);

		if (i.type == SSADef.I_LEAVEINL)
		{
			method = i.refMthd;
			locals = method.varSize;
		}
		else
			i.putInt(0xD65F03C0);
	}

	private boolean scalar(int type)
	{
		if (type == 1 || type == 2 || type == 3 || type == 4 || type == 5 || type == 8 || type == 9 || type == -1)
			return true;

		fatalError("arm64 unsupported SSA scalar type " + type);
		return false;
	}

	private void convert(Instruction i, int reg, int type)
	{
		switch (type)
		{
			case 1:
				i.putInt(0x93401C00 | reg << 5 | reg);
				break; //sxtb
			case 2:
				i.putInt(0x93403C00 | reg << 5 | reg);
				break; //sxth
			case 3:
				i.putInt(0xD3403C00 | reg << 5 | reg);
				break; //uxth
			case 4:
				i.putInt(0x93407C00 | reg << 5 | reg);
				break; //sxtw
		}
	}

	private int memory(int type, boolean read)
	{
		switch (type)
		{
			case 1:
				return read ? 0x39800000 : 0x39000000;
			case 2:
				return read ? 0x79800000 : 0x79000000;
			case 3:
				return read ? 0x79400000 : 0x79000000;
			case 4:
				return read ? 0xB9800000 : 0xB9000000;
			case 5:
				return read ? 0xB9400000 : 0xB9000000;
			case 9:
			case 8:
			case -1:
				return read ? 0xF9400000 : 0xF9000000;
		}

		fatalError("arm64 unsupported load/store size " + type);
		return 0;
	}

	private void memory(Instruction i, int type, boolean read, int reg, int base, int off)
	{
		int op = memory(type, read);
		int shift = op >>> 30;

		if (off >= 0 && (off & ((1 << shift) - 1)) == 0 && (off >> shift) < 4096)
			i.putInt(op | (off >> shift) << 10 | base << 5 | reg);
		else if (off >= -256 && off < 256)
			i.putInt((op & ~0x01000000) | (off & 511) << 12 | base << 5 | reg);
		else
		{
			address(i, ADDRESS, base, off);
			i.putInt(op | ADDRESS << 5 | reg);
		}
	}

	private boolean floating(int type)
	{
		return type == 5 || type == 9;
	}

	private void toFloatReg(Instruction i, int type, int fp, int cpu)
	{
		i.putInt((type == 9 ? 0x9E670000 : 0x1E270000) | cpu << 5 | fp);
	}

	private void fromFloatReg(Instruction i, int type, int cpu, int fp)
	{
		i.putInt((type == 9 ? 0x9E660000 : 0x1E260000) | fp << 5 | cpu);
	}

	private void floatingOp(Instruction i)
	{
		int type = i.iPar1, width = type == 9 ? 0x400000 : 0;
		load(i, LEFT, i.type == SSADef.I_CMP ? i.reg0 : i.reg1);
		toFloatReg(i, type, 0, LEFT);
		if (i.type != SSADef.I_NEG)
		{
			load(i, RIGHT, i.type == SSADef.I_CMP ? i.reg1 : i.reg2);
			toFloatReg(i, type, 1, RIGHT);
		}

		int op;
		switch (i.type)
		{
			case SSADef.I_ADD:
				op = 0x1E212800;
				break;
			case SSADef.I_SUB:
				op = 0x1E213800;
				break;
			case SSADef.I_MUL:
				op = 0x1E210800;
				break;
			case SSADef.I_DIV:
				op = 0x1E211800;
				break;
			case SSADef.I_NEG:
				op = 0x1E214000;
				break;

			case SSADef.I_CMP:
				i.putInt(0x1E212000 | width); //fcmp s0,s1 or d0,d1

				int cond;
				switch (i.iPar2)
				{
					case Ops.C_EQ:
						cond = 0;
						break;
					case Ops.C_NE:
						cond = 1;
						break;
					case Ops.C_LW:
						cond = 4;
						break; //MI excludes unordered
					case Ops.C_LE:
						cond = 9;
						break; //LS excludes unordered
					case Ops.C_GE:
						cond = 10;
						break;
					case Ops.C_GT:
						cond = 12;
						break;
					default:
						fatalError("arm64 invalid FP comparison");
						return;
				}

				i.putInt(0x1A9F07E0 | (cond ^ 1) << 12 | RESULT); //cset w11,cond
				i.putInt(0x7100001F | RESULT << 5); //cmp w11,#0
				return;

			default:
				fatalError("arm64 unsupported FP operation " + i.type);
				return;
		}

		i.putInt(op | width);
		fromFloatReg(i, type, RESULT, 0);
		store(i, i.reg0, RESULT);
	}

	private void floatConvert(Instruction i)
	{
		int to = i.iPar1, from = i.iPar2;
		load(i, RESULT, i.reg1);

		if (floating(from))
		{
			toFloatReg(i, from, 0, RESULT);
			if (floating(to))
			{
				if (to != from)
					i.putInt(to == 9 ? 0x1E22C000 : 0x1E624000); //fcvt
				fromFloatReg(i, to, RESULT, 0);
			}
			else
			{
				i.putInt(0x1E380000 | (from == 9 ? 0x400000 : 0)
						| (to == 8 ? 0x80000000 : 0) | RESULT); //fcvtzs
				convert(i, RESULT, to);
			}
		}
		else
		{
			i.putInt(0x1E220000 | (to == 9 ? 0x400000 : 0)
					| (from == 8 ? 0x80000000 : 0) | RESULT << 5); //scvtf
			fromFloatReg(i, to, RESULT, 0);
		}

		store(i, i.reg0, RESULT);
	}

	private void binary(Instruction i, int op)
	{
		if (!scalar(i.iPar1))
			return;

		int left = source(i, i.reg1, LEFT);
		int right = source(i, i.reg2, RIGHT);
		int dst = destination(i.reg0);

		if (i.iPar1 == 8 || i.iPar1 == -1)
			op |= 0x80000000;

		i.putInt(op | right << 16 | left << 5 | dst);
		convert(i, dst, i.iPar1);
		store(i, i.reg0, dst);
	}

	private void dereference(Instruction i)
	{
		int left = source(i, i.reg1, LEFT);
		int right = source(i, i.reg2, RIGHT);
		int dst = destination(i.reg0);
		int size = i.iPar2 < 0 ? -i.iPar2 : i.iPar2;

		// Reference slots grow backwards from the object header.
		if (size == 1 || size == 2 || size == 4 || size == 8)
		{
			int op = i.iPar2 < 0 ? 0xCB000000 : 0x8B000000;
			int shift = size == 1 ? 0 : size == 2 ? 1 : size == 4 ? 2 : 3;
			i.putInt(op | right << 16 | shift << 10 | left << 5 | dst);
		}
		else
		{
			immediate(i, RESULT, i.iPar2);
			i.putInt(0x9B000000 | RESULT << 16 | left << 10 | right << 5 | dst); //madd
		}

		address(i, dst, dst, i.iPar1);
		store(i, i.reg0, dst);
	}

	private void callMethod(Instruction i)
	{
		if (executionBias != 0)
		{
			immediate(i, RIGHT, executionBias);
			i.putInt(0x8B000000 | RIGHT << 16 | LEFT << 5 | LEFT);
		}

		address(i, LEFT, LEFT, ctx.codeStart);
		i.putInt(0xD63F0000 | LEFT << 5); //blr x9
	}

	private void packDarwinArguments(Instruction i)
	{
		// Darwin uses naturally aligned stack arguments after x0-x7.
		int source = 0, offset = 0;
		for (Param p = i.refMthd.param; p != null; p = p.nextParam)
		{
			if (source >= 64)
			{
				int width = TypeRef.getMinSize(p.type.baseType);
				if (width == 0)
					width = 8;

				offset = (offset + width - 1) & -width;
				memory(i, 8, true, LEFT, STACK, source - 64);
				memory(i, width, false, LEFT, STACK, offset);
				offset += width;
			}

			source += 8;
		}
	}

	private void callback(Instruction i)
	{
		// Two instructions per argument, followed by the indirect call and result conversion.
		int size = i.iPar2;

		if (i.code.length < size + 32)
			i.code = new byte[size + 32];

		// Compact spills into the consumed argument slots. Darwin packs them at natural alignment.
		boolean packed = !(ctx.imgOut instanceof WinDLL || ctx.imgOut instanceof ELFLibrary);
		int general = 0, vector = 0, source = 0, offset = 0;
		for (Param p = i.refMthd.param; p != null; p = p.nextParam)
		{
			int type = p.type.baseType;
			boolean fp = type == StdTypes.T_FLT || type == StdTypes.T_DBL;
			int reg = fp ? vector++ : general++;

			if (reg >= 8)
			{
				int width = packed && type > 0 ? TypeRef.getMinSize(type) : 8;
				offset = (offset + width - 1) & -width;
				memory(i, 8, true, LEFT, STACK, source);
				memory(i, width, false, LEFT, STACK, offset);
				offset += width;
			}
			else if (fp)
			{
				memory(i, 8, true, LEFT, STACK, source);
				toFloatReg(i, type == StdTypes.T_DBL ? 9 : 5, reg, LEFT);
			}
			else
				memory(i, 8, true, reg, STACK, source);

			source += 8;
		}

		memory(i, 8, true, LEFT, STACK, size);
		i.putInt(0xB5000069); //cbnz x9,call
		i.putInt(0x2A1F03E0); //mov w0,wzr
		int skip = i.size;
		i.putInt(0);
		i.putInt(0xD63F0120); //blr x9

		int type = i.iPar1;

		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
			fromFloatReg(i, type == StdTypes.T_DBL ? 9 : 5, 0, 0);
		else if (type == StdTypes.T_BOOL)
			i.putInt(0x53001C00); //uxtb w0,w0
		else
			convert(i, 0, type);

		i.replaceInt(skip, 0x14000000 | (i.size - skip) >> 2);
		address(i, STACK, STACK, size + 16);
	}

	private void lower(Instruction i)
	{
		int type = i.iPar1, left, right, dst;

		if (i.type == SSADef.I_CONV && (floating(type) || floating(i.iPar2)))
		{
			floatConvert(i);
			return;
		}

		if (floating(type) && (i.type == SSADef.I_ADD || i.type == SSADef.I_SUB || i.type == SSADef.I_MUL
				|| i.type == SSADef.I_DIV || i.type == SSADef.I_NEG || i.type == SSADef.I_CMP))
		{
			floatingOp(i);
			return;
		}

		if (type == -2 && (i.type & SSADef.IP_size) != 0
				&& i.type != SSADef.I_SAVE && i.type != SSADef.I_REST)
		{
			lowerInterface(i);
			return;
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
				break;

			case SSADef.I_ALLOCREG:
				scalar(type);
				break;

			case I_MAGC:
				if (i.inlineUnitSize != 4 || (i.size & 3) != 0)
					fatalError("arm64 native assembly requires MAGIC.inline32 instruction words");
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
				i.putInt(0xA9BF53F3); //stp x19,x20,[sp,#-16]!
				break;
			case RESTORE_CONTEXT:
				i.putInt(0xA8C153F3); //ldp x19,x20,[sp],#16
				break;

			case NATIVE_STACK:
				address(i, STACK, STACK, -i.iPar2);
				break;
			case NATIVE_PARAMETER:
				left = source(i, i.reg0, LEFT);
				memory(i, 8, false, left, STACK, i.iPar2);
				break;
			case NATIVE_CALL:
				if (i.refMthd == null && executionBias != 0)
				{
					// The cached import address moves with the image. Patch ADRP and ADD after placement.
					i.putInt(0);
					i.putInt(0);
				}

				//Pass the first eight arguments in x0-x7 and leave the rest at sp.
				int size = (i.iPar2 + 15) & ~15;
				int skip = size > 64 ? 64 : size;
				for (int n = 0; n < 8 && n * 8 < i.iPar2; n++)
					memory(i, 8, true, n, STACK, n * 8);

				address(i, STACK, STACK, skip);

				if (i.refMthd != null)
				{
					if (size > 64 && ctx.imgOut instanceof SharedLibrary && !(ctx.imgOut instanceof WinDLL) && !(ctx.imgOut instanceof ELFLibrary))
						packDarwinArguments(i);

					// The linker resolves this BL against the SDK function or library import stub.
					i.lPar = i.size;
					i.putInt(0x94000000);

					if (type == StdTypes.T_BOOL)
						i.putInt(0x53001C00); //uxtb w0,w0
					else
						convert(i, 0, type);

					if (size > skip && ctx.imgOut instanceof SharedLibrary)
						address(i, STACK, STACK, size - skip);

					break;
				}

				if (executionBias == 0)
					immediate(i, LEFT, i.lPar);

				memory(i, 8, true, LEFT, LEFT, 0);
				i.putInt(0xD63F0120); //blr x9

				if (type == StdTypes.T_INT)
					convert(i, 0, 4); //native int results occupy w0

				address(i, STACK, STACK, size - skip);
				break;

			case CALL_CALLBACK:
				callback(i);
				break;

			case CALL_INT_CALLBACK:
				i.putInt(0xF84107E1); //ldr x1,[sp],#16
				i.putInt(0xF84107E0); //ldr x0,[sp],#16
				i.putInt(0xF84107E9); //ldr x9,[sp],#16
				i.putInt(0xB5000069); //cbnz x9,call
				i.putInt(0x2A1F03E0); //mov w0,wzr
				i.putInt(0x14000002); //b done
				i.putInt(0xD63F0120); //blr x9
				convert(i, 0, 4); //sign-extend the callback result from w0
				break;

			case LIBRARY_BARRIER:
				i.putInt(0xD5033BBF); //dmb ish
				break;

			case LIBRARY_ADDRESS:
				dst = destination(i.reg0);
				i.putInt(0x90000000 | dst);
				i.putInt(0x91000000 | dst << 5 | dst);
				store(i, i.reg0, dst);
				break;

			case IMAGE_ADDRESS:
				i.putInt(0); //ADRP and ADD patched after placement
				i.putInt(0);
				store(i, i.reg0, destination(i.reg0));
				break;

			case SSADef.I_LOADnp:
			case SSADef.I_LOADim_i:
			case SSADef.I_LOADim_l:
			case SSADef.I_LOADim_p:
				if (i.type != SSADef.I_LOADim_p && !scalar(type))
					break;

				dst = destination(i.reg0);
				immediate(i, dst, i.type == SSADef.I_LOADnp ? 0L :
						i.type == SSADef.I_LOADim_l ? i.lPar : (long) i.iPar2);
				store(i, i.reg0, dst);
				break;

			case SSADef.I_LOADaddr:
				left = source(i, i.reg1, LEFT);
				dst = destination(i.reg0);
				address(i, dst, left, i.reg1 == SSADef.R_BASE && type >= 0 ? 16 + 2 * type : type);
				store(i, i.reg0, dst);
				break;

			case SSADef.I_LOADval:
			case SSADef.I_LOADcmplx:
				left = source(i, i.reg1, LEFT);
				dst = destination(i.reg0);
				memory(i, type, true, dst, left, i.iPar2);
				store(i, i.reg0, dst);
				break;

			case SSADef.I_ASSIGN:
			case SSADef.I_ASSIGNcmplx:
				left = source(i, i.reg0, LEFT);
				right = source(i, i.reg1, RIGHT);
				memory(i, type, false, right, left, i.iPar2);
				break;

			case SSADef.I_COPY:
				if (!scalar(type))
					break;

				left = source(i, i.reg1, LEFT);
				store(i, i.reg0, left);
				break;

			case SSADef.I_CONV:
				if (!scalar(type) || !scalar(i.iPar2))
					break;

				dst = destination(i.reg0);
				load(i, dst, i.reg1);
				convert(i, dst, type);
				store(i, i.reg0, dst);
				break;

			case SSADef.I_ADD:
				binary(i, 0x0B000000);
				break;
			case SSADef.I_SUB:
				binary(i, 0x4B000000);
				break;
			case SSADef.I_AND:
				binary(i, 0x0A000000);
				break;
			case SSADef.I_OR:
				binary(i, 0x2A000000);
				break;
			case SSADef.I_XOR:
				binary(i, 0x4A000000);
				break;
			case SSADef.I_MUL:
				binary(i, 0x1B007C00);
				break;

			case SSADef.I_DIV:
			case SSADef.I_MOD:
				if (!(type == 1 || type == 2 || type == 3 || type == 4 || type == 8))
				{
					fatalError("arm64 invalid integral division");
					break;
				}

				load(i, LEFT, i.reg1);
				load(i, RIGHT, i.reg2);
				int width = type == 8 ? 0x80000000 : 0;

				i.putInt(width | 0x35000040 | RIGHT); //cbnz divisor,+8
				i.putInt(0xD4200040); //brk #2 for integer division by zero

				i.putInt(width | 0x1AC00C00 | RIGHT << 16 | LEFT << 5 | RESULT); //sdiv
				if (i.type == SSADef.I_MOD)
					i.putInt(width | 0x1B008000 | RIGHT << 16 | LEFT << 10 | RESULT << 5 | RESULT); //msub

				convert(i, RESULT, type);
				store(i, i.reg0, RESULT);
				break;

			case SSADef.I_SHL:
				binary(i, 0x1AC02000);
				break;
			case SSADef.I_SHRL:
				binary(i, 0x1AC02400);
				break;
			case SSADef.I_SHRA:
				binary(i, 0x1AC02800);
				break;

			case SSADef.I_NEG:
			case SSADef.I_NOT:
			case SSADef.I_BINV:
				if (i.type != SSADef.I_BINV && !scalar(type))
					break;

				load(i, LEFT, i.reg1);
				if (i.type == SSADef.I_BINV)
					i.putInt(0x52000000 | LEFT << 5 | RESULT); //eor w11,w9,#1
				else
				{
					i.putInt((i.type == SSADef.I_NEG ? 0xCB0003E0 : 0xAA2003E0) | LEFT << 16 | RESULT);
					convert(i, RESULT, type);
				}
				store(i, i.reg0, RESULT);
				break;

			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				load(i, LEFT, i.reg0);
				i.putInt(memory(type, true) | LEFT << 5 | RESULT);
				address(i, RESULT, RESULT, i.type == SSADef.I_INCmem ? 1 : -1);
				i.putInt(memory(type, false) | LEFT << 5 | RESULT);
				break;

			case SSADef.I_CMP:
				if (!scalar(type))
					break;

				left = source(i, i.reg0, LEFT);
				right = source(i, i.reg1, RIGHT);
				i.putInt((type == 8 || type == -1 ? 0xEB00001F : 0x6B00001F) | right << 16 | left << 5);
				break;

			case SSADef.I_TFBUILD:
				i.putInt(0); //ADR x11,handler
				load(i, LEFT, i.reg0);
				address(i, RIGHT, FRAME, type);

				i.putInt(0xF940000C | LEFT << 5); //ldr x12,[currentThrowFrame]
				i.putInt(0xA900000C | RESULT << 10 | RIGHT << 5); //stp previous,handler,[frame]
				i.putInt(0xA9010000 | 20 << 10 | RIGHT << 5 | 19);
				address(i, 12, STACK, 0);
				i.putInt(0xA9020000 | 12 << 10 | RIGHT << 5 | FRAME);
				i.putInt(0xF900181F | RIGHT << 5);

				i.putInt(0xF9000000 | LEFT << 5 | RIGHT);
				break;

			case SSADef.I_TFUPD1:
				break;
			case SSADef.I_TFUPD2:
				i.putInt(0); //ADR x11,handler
				address(i, RIGHT, FRAME, type);
				i.putInt(0xF9000400 | RIGHT << 5 | RESULT);
				break;

			case SSADef.I_TFRESET:
				load(i, LEFT, i.reg0);
				address(i, RIGHT, FRAME, type);
				i.putInt(0xF9400000 | RIGHT << 5 | RESULT);
				i.putInt(0xF9000000 | LEFT << 5 | RESULT);
				break;

			case SSADef.I_EXCEPT:
				if (type != SSADef.E_BOUND)
					fatalError("arm64 unknown native exception");

				i.putInt(0xD4200020); //brk #1 for SJC native bounds exceptions
				break;

			case SSADef.I_JUMP:
				i.putInt(0);
				break;

			case SSADef.I_PUSH:
			case SSADef.I_PUSHnp:
			case SSADef.I_PUSHim_i:
			case SSADef.I_PUSHim_l:
				if (i.type == SSADef.I_PUSH && scalar(type))
					left = source(i, i.reg0, LEFT);
				else if (i.type == SSADef.I_PUSHnp || (i.type == SSADef.I_PUSHim_i && i.iPar2 == 0) ||
						(i.type == SSADef.I_PUSHim_l && i.lPar == 0))
					left = 31;
				else
				{
					left = LEFT;
					immediate(i, left, i.type == SSADef.I_PUSHim_l ? i.lPar : (long) i.iPar2);
				}

				i.putInt(0xF81F0FE0 | left); //str Xt,[sp,#-16]!
				break;

			case SSADef.I_POP:
				if (!scalar(type))
					break;

				dst = destination(i.reg0);
				i.putInt(0xF84107E0 | dst); //ldr Xt,[sp],#16
				store(i, i.reg0, dst);
				break;

			case SSADef.I_CALLim_p:
				i.putInt(0x94000000);
				addToCodeRefFixupList(i, 0);
				break;

			case NULL_INTERFACE_ARG:
				i.putInt(0xA9BE7FFF); //stp xzr,xzr,[sp,#-32]!
				break;

			case SSADef.I_MOVEMAP:
				mapRegister(i, i.reg0, 0, false);
				break;

			case SSADef.I_CALLind:
				mapRegister(i, i.reg0, LEFT, true);
				memory(i, 4, true, LEFT, LEFT, type);
				i.putInt(0xF8606800 | LEFT << 16 | 19 << 5 | LEFT);
				callMethod(i);
				break;

			case SSADef.I_CALL:
				left = source(i, i.reg0, LEFT);
				memory(i, 8, true, LEFT, left, type);
				callMethod(i);
				break;

			case SSADef.I_BOUND:
				left = source(i, i.reg0, LEFT);
				right = source(i, i.reg1, RIGHT);
				memory(i, 4, true, LEFT, left, type);
				i.putInt(0x6B00001F | LEFT << 16 | right << 5);
				break;

			case SSADef.I_DEREF:
				dereference(i);
				break;

			default:
				fatalError("arm64 unsupported SSA instruction " + (i.type & SSADef.ICODEMASK));
		}
	}
}

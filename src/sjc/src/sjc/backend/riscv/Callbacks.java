/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.riscv;

import sjc.backend.Instruction;
import sjc.compbase.Modifier;
import sjc.compbase.Mthd;
import sjc.compbase.Param;
import sjc.compbase.StdTypes;
import sjc.output.RISCVElf;

/**
 * RISC-V psABI callback entry and indirect calls. Linux uses LP64D,
 * firmware passes floating-point values in integer registers.
 *
 * @author Konloch
 * @date 12/21/2026
 */
abstract class Callbacks extends ControlFlow
{
	static final int NATIVE_STACK = -10, NATIVE_PARAMETER = -11, CALL_CALLBACK = -12, CALL_INT_CALLBACK = -13;
	private static final int NATIVE_SP = 6;

	Callbacks(int size)
	{
		super(size);
	}

	final int stackBytes(int bytes)
	{
		return bytes * (wide ? 2 : 4);
	}

	private boolean floatRegister(int type)
	{
		return (type == StdTypes.T_FLT || type == StdTypes.T_DBL) && ctx.imgOut instanceof RISCVElf && ((RISCVElf) ctx.imgOut).linux;
	}

	private void transfer(Instruction i, int type, int reg, int value, boolean incoming)
	{
		int format = type == StdTypes.T_DBL ? 0x02000000 : 0;

		if (incoming)
			op(i, 0xE0000053 | format, value, reg, 0); //fmv.x.w or fmv.x.d
		else
			op(i, 0xF0000053 | format, reg, value, 0); //fmv.w.x or fmv.d.x
	}

	private void normalize(Instruction i, int reg, int type)
	{
		if (type == StdTypes.T_BOOL)
			imm(i, 0x7013, reg, reg, 255);
		else if (type >= StdTypes.T_BYTE && type <= StdTypes.T_INT)
			convert(i, reg, type);
	}

	private void arguments(Instruction i, Mthd method, boolean incoming, int source)
	{
		int general = 0, fp = 0, spill = 0;
		for (Param p = method.param; p != null; p = p.nextParam)
		{
			int type = p.type.getRegType(ctx);
			int offset = incoming ? stackBytes(p.relOff) : source;
			int words = !wide && (type == StdTypes.T_LONG || type == StdTypes.T_DBL) ? 2 : 1;
			source += words * relocBytes;

			if (type == StdTypes.T_DPTR)
			{
				fatalError("RISC-V callbacks cannot pass interface references");
				return;
			}

			if (fp < 8 && floatRegister(type))
			{
				if (!incoming)
					read(i, TEMP, STACK, offset, -1);

				transfer(i, type, PRIMARY + fp++, TEMP, incoming);

				if (incoming)
					write(i, TEMP, STACK, offset, -1);

				continue;
			}

			// A 64-bit argument on RV32 can straddle a7 and the caller's stack.
			if (general >= 8 && words == 2)
				spill = (spill + 7) & ~7;

			for (int n = 0; n < words; n++)
			{
				int reg = general < 8 ? PRIMARY + general : TEMP;

				if (incoming)
				{
					if (general >= 8)
						read(i, TEMP, NATIVE_SP, spill, -1);

					normalize(i, reg, type);
					write(i, reg, STACK, offset, -1);
				}
				else
				{
					read(i, reg, STACK, offset, -1);
					normalize(i, reg, type);

					if (general >= 8)
						write(i, TEMP, STACK, spill, -1);
				}

				if (general >= 8)
					spill += relocBytes;

				general++;
				offset += relocBytes;
			}
		}
	}

	final void enterCallback(Instruction i, Mthd method)
	{
		if ((method.modifier & Modifier.M_STAT) == 0 || method.retRegType == StdTypes.T_DPTR)
		{
			fatalError("RISC-V callbacks require a static method with a scalar or void result");
			return;
		}

		int size = 256 + method.parCnt * 80;
		if (i.code.length < size)
			i.code = new byte[size];

		// Save the callee-saved registers used by Java. The normal frame saves s0 and ra.
		move(i, NATIVE_SP, STACK);
		address(i, STACK, STACK, -4 * relocBytes);
		write(i, UNIT, STACK, 0, -1);
		write(i, INSTANCE, STACK, relocBytes, -1);
		write(i, COMPARE, STACK, 2 * relocBytes, -1);
		write(i, FUNCTION, STACK, 3 * relocBytes, -1);

		address(i, STACK, STACK, -stackBytes(method.parSize));
		arguments(i, method, true, 0);
		constant(i, UNIT, mem.getAddrAsInt(method.owner.outputLocation, 0) & 0xFFFFFFFFL);
		move(i, INSTANCE, 0);
	}

	final void leaveCallback(Instruction i, Mthd method)
	{
		if (floatRegister(method.retRegType))
			transfer(i, method.retRegType, PRIMARY, PRIMARY, false);
		else
			normalize(i, PRIMARY, method.retRegType);

		read(i, UNIT, STACK, 0, -1);
		read(i, INSTANCE, STACK, relocBytes, -1);
		read(i, COMPARE, STACK, 2 * relocBytes, -1);
		read(i, FUNCTION, STACK, 3 * relocBytes, -1);
		address(i, STACK, STACK, 4 * relocBytes);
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
		Instruction i = getUnlinkedInstruction();
		i.type = NATIVE_PARAMETER;
		i.iPar1 = type == StdTypes.T_LONG || type == StdTypes.T_DBL ? 8 : -1;
		i.iPar2 = offset;
		i.reg0 = src;
		appendInstruction(i);
	}

	@Override
	public void genCallIntCallback(boolean windows)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = CALL_INT_CALLBACK;
		i.iPar1 = StdTypes.T_INT;
		i.iPar2 = 32;
		appendInstruction(i);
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

	final void callback(Instruction i)
	{
		int size = i.iPar2;

		if (i.type == CALL_INT_CALLBACK)
		{
			read(i, PRIMARY, STACK, 16, 4);
			read(i, PRIMARY + 1, STACK, 0, 4);
		}
		else
		{
			int capacity = 128 + i.refMthd.parCnt * 80;
			if (i.code.length < capacity)
				i.code = new byte[capacity];

			// RV32 stack alignment can insert padding between a word and a double word.
			// Leave room below the staged arguments so spills never overwrite unread values.
			int extra = !wide && size > 32 ? size : 0;
			address(i, STACK, STACK, -extra);
			arguments(i, i.refMthd, false, extra);
			size += extra;
		}

		read(i, TEMP, STACK, size, -1);
		emit(i, branch(1, TEMP, 0, 16));
		move(i, PRIMARY, 0);
		move(i, PRIMARY + 1, 0);
		int skip = i.size;
		emit(i, 0);
		imm(i, 0x67, RETURN, TEMP, 0);

		if (floatRegister(i.iPar1))
			transfer(i, i.iPar1, PRIMARY, PRIMARY, true);
		else
			normalize(i, PRIMARY, i.iPar1);

		i.replaceInt(skip, branch(0, 0, 0, i.size - skip));
		address(i, STACK, STACK, size + 16);
	}
}
